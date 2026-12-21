package com.courts.registry;

import io.javalin.Javalin;
import io.javalin.http.Context;

import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.Year;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single-page court registration.
 *
 * An employee picks their court, types their name and their 11-digit WhatsApp number and saves.
 * The server adds what only the server can see: the client IP from the request itself, the
 * router's default gateway as the first hop of a traceroute toward that client, and the router
 * and device MAC addresses from the server's own neighbour table.
 *
 * Every one of those lookups may fail on a locked-down network. A field that cannot be resolved
 * is stored empty; the save still goes through. The page never claims to read them from the
 * browser, because it cannot.
 */
public final class App {

    static final String VERSION = "1.0.4";

    private static Db db;
    private static NetInfo net;
    private static boolean trustProxy;
    private static String indexHtml;

    private static final Map<String, String> ASSET_TYPES = new HashMap<>();
    private static final Map<String, byte[]> ASSETS = new ConcurrentHashMap<>();

    static {
        ASSET_TYPES.put("emblem.png", "image/png");
        ASSET_TYPES.put("scales.png", "image/png");
        ASSET_TYPES.put("watermark.png", "image/png");
        ASSET_TYPES.put("favicon.ico", "image/x-icon");
        ASSET_TYPES.put("jf-flat.woff", "font/woff");
        ASSET_TYPES.put("notie.css", "text/css");
        ASSET_TYPES.put("notie.js", "application/javascript");
    }

    public static void main(String[] args) throws Exception {
        if (System.getProperty("org.slf4j.simpleLogger.defaultLogLevel") == null) {
            System.setProperty("org.slf4j.simpleLogger.defaultLogLevel",
                    System.getenv().getOrDefault("LOG_LEVEL", "warn"));
        }

        int port = intArg(args, "--port", envInt("PORT", 8080));
        Path dataDir = AppDir.dataDirectory(args);
        trustProxy = hasFlag(args, "--trust-proxy")
                || "true".equalsIgnoreCase(System.getenv().getOrDefault("TRUST_PROXY", "false"));
        Files.createDirectories(dataDir);

        Path dbFile = dataDir.resolve("court-registration.db");
        db = new Db(dbFile);
        net = new NetInfo();

        CourtSeed seed = CourtSeed.load(dataDir);
        int courtCount = seed.apply(db);

        Javalin app = Javalin.create(config -> {
            config.showJavalinBanner = false;
            config.http.defaultContentType = "application/json; charset=utf-8";
            // Identity assets (emblem, scales icon, JF Flat, notie) ship inside the jar
            // and are served by the /assets route below.
        });

        app.get("/", ctx -> html(ctx, indexHtml()));
        app.get("/index.html", ctx -> html(ctx, indexHtml()));
        app.get("/health", ctx -> ctx.result("ok"));
        app.get("/assets/{file}", App::asset);
        app.get("/api/courts", ctx -> ctx.json(Collections.singletonMap("courts", db.courts())));
        app.post("/api/register", App::register);
        app.get("/api/records.csv", App::recordsCsv);

        app.start("0.0.0.0", port);
        banner(port, dbFile, seed, courtCount);
    }

    // ---------------------------------------------------------------- routes

    private static void register(Context ctx) {
        RegisterRequest req;
        try {
            req = ctx.bodyAsClass(RegisterRequest.class);
        } catch (Exception e) {
            fail(ctx, 400, "bad_request", "تعذر قراءة البيانات المرسلة. حدّث الصفحة وحاول تاني.");
            return;
        }
        if (req == null) {
            fail(ctx, 400, "bad_request", "تعذر قراءة البيانات المرسلة. حدّث الصفحة وحاول تاني.");
            return;
        }

        if (req.courtId == null) {
            fail(ctx, 400, "court_required", "اختر المحكمة الأول.");
            return;
        }
        Map<String, Object> court = db.court(req.courtId);
        if (court == null) {
            fail(ctx, 400, "court_unknown", "المحكمة المختارة مش موجودة في القائمة. حدّث الصفحة واختار تاني.");
            return;
        }

        String name = Validation.displayName(req.name);
        if (name == null) {
            fail(ctx, 400, "name_invalid", "اكتب اسم الموظف (حرفين على الأقل، وأقل من 80 حرف).");
            return;
        }
        String nameKey = Validation.nameKey(name);

        String phone = Validation.phone(req.phone);
        if (phone == null) {
            fail(ctx, 400, "phone_invalid", "رقم الواتساب لازم يكون 11 رقم بالظبط، أرقام إنجليزي من غير مسافات.");
            return;
        }

        Map<String, Object> sameName = db.registrationByNameKey(nameKey);
        if (sameName != null) {
            fail(ctx, 409, "duplicate_name",
                    "الاسم «" + name + "» مسجّل بالفعل في «" + sameName.get("court_name") + "».");
            return;
        }
        Map<String, Object> samePhone = db.registrationByPhone(phone);
        if (samePhone != null) {
            fail(ctx, 409, "duplicate_phone",
                    "رقم الواتساب " + phone + " مسجّل بالفعل باسم «" + samePhone.get("employee_name") + "».");
            return;
        }

        String ip = clientIp(ctx);
        Map<String, Object> onDevice = ip.isEmpty() ? null : db.registrationByDeviceIp(ip);
        boolean confirmed = Boolean.TRUE.equals(req.confirmDevice);
        if (onDevice != null && !confirmed) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("ok", false);
            body.put("code", "device_registered");
            body.put("existingName", onDevice.get("employee_name"));
            body.put("existingCourt", onDevice.get("court_name"));
            body.put("existingAt", onDevice.get("created_at"));
            body.put("message", "الجهاز ده مسجّل قبل كده باسم «" + onDevice.get("employee_name")
                    + "» في «" + onDevice.get("court_name")
                    + "». لو الموظف مختلف فعلًا، اضغط تأكيد التسجيل على نفس الجهاز.");
            ctx.status(409).json(body);
            return;
        }

        // Everything below is best-effort. A missing tool or a silent network leaves the field empty.
        String gateway = net.gatewayFor(ip);
        String routerMac = gateway == null ? null : net.macFor(gateway);
        String deviceMac = net.macFor(ip);

        String courtName = String.valueOf(court.get("name"));
        try {
            Map<String, Object> record = db.insert(
                    req.courtId, courtName, name, nameKey, phone,
                    emptyToNull(gateway), emptyToNull(routerMac), emptyToNull(ip), emptyToNull(deviceMac),
                    OffsetDateTime.now().toString());
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("ok", true);
            body.put("record", record);
            ctx.json(body);
        } catch (SQLException e) {
            // A concurrent save may have slipped past the checks above; the unique constraints win.
            Map<String, Object> byName = db.registrationByNameKey(nameKey);
            if (byName != null) {
                fail(ctx, 409, "duplicate_name",
                        "الاسم «" + name + "» مسجّل بالفعل في «" + byName.get("court_name") + "».");
                return;
            }
            Map<String, Object> byPhone = db.registrationByPhone(phone);
            if (byPhone != null) {
                fail(ctx, 409, "duplicate_phone",
                        "رقم الواتساب " + phone + " مسجّل بالفعل باسم «" + byPhone.get("employee_name") + "».");
                return;
            }
            ctx.status(500).json(Collections.singletonMap("ok", false));
            System.err.println("save failed: " + e.getMessage());
        }
    }

    private static void recordsCsv(Context ctx) {
        List<Map<String, Object>> rows = db.all();
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF'); // BOM so Excel opens the Arabic correctly
        sb.append("id,المحكمة,اسم الموظف,رقم الواتساب,الراوتر جيت واي,ماك الراوتر,آي بي الجهاز,ماك الجهاز,وقت التسجيل\r\n");
        for (Map<String, Object> r : rows) {
            sb.append(csv(r.get("id"))).append(',')
              .append(csv(r.get("court_name"))).append(',')
              .append(csv(r.get("employee_name"))).append(',')
              .append(csv(r.get("phone"))).append(',')
              .append(csv(r.get("router_gateway"))).append(',')
              .append(csv(r.get("router_mac"))).append(',')
              .append(csv(r.get("device_ip"))).append(',')
              .append(csv(r.get("device_mac"))).append(',')
              .append(csv(r.get("created_at"))).append("\r\n");
        }
        ctx.contentType("text/csv; charset=utf-8");
        ctx.header("Content-Disposition", "attachment; filename=\"registrations.csv\"");
        ctx.result(sb.toString());
    }

    // --------------------------------------------------------------- helpers

    private static String csv(Object value) {
        if (value == null) return "";
        String s = String.valueOf(value);
        if (s.indexOf(',') >= 0 || s.indexOf('"') >= 0 || s.indexOf('\n') >= 0) {
            return '"' + s.replace("\"", "\"\"") + '"';
        }
        return s;
    }

    /** The four identity files, with an exact content type and a long cache. */
    private static void asset(Context ctx) {
        String name = ctx.pathParam("file");
        String type = ASSET_TYPES.get(name);
        if (type == null) {
            ctx.status(404).result("not found");
            return;
        }
        byte[] bytes = ASSETS.computeIfAbsent(name, key -> {
            try (InputStream in = App.class.getResourceAsStream("/public/assets/" + key)) {
                return in == null ? new byte[0] : in.readAllBytes();
            } catch (Exception e) {
                return new byte[0];
            }
        });
        if (bytes.length == 0) {
            ctx.status(404).result("not found");
            return;
        }
        ctx.contentType(type);
        ctx.header("Cache-Control", "public, max-age=604800, immutable");
        ctx.result(bytes);
    }

    private static void html(Context ctx, String body) {
        ctx.contentType("text/html; charset=utf-8");
        ctx.result(body);
    }

    private static void fail(Context ctx, int status, String code, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ok", false);
        body.put("code", code);
        body.put("message", message);
        ctx.status(status).json(body);
    }

    private static String clientIp(Context ctx) {
        String ip = null;
        if (trustProxy) {
            String forwarded = ctx.header("X-Forwarded-For");
            if (forwarded != null && !forwarded.trim().isEmpty()) {
                ip = forwarded.split(",")[0].trim();
            }
        }
        if (ip == null || ip.isEmpty()) {
            ip = ctx.ip();
        }
        if (ip == null) return "";
        if (ip.startsWith("::ffff:")) ip = ip.substring(7);
        return ip.trim();
    }

    private static String emptyToNull(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    private static String indexHtml() {
        if (indexHtml == null) {
            try (InputStream in = App.class.getResourceAsStream("/public/index.html")) {
                if (in == null) throw new IllegalStateException("missing resource");
                indexHtml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (Exception e) {
                indexHtml = "<!doctype html><meta charset=\"utf-8\"><h1>index.html غير موجود في الجرة</h1>";
            }
        }
        // The copyright year is the machine's own date, stamped on every request, so it
        // becomes 2027 by itself on 1 January with nothing to edit and no restart.
        return indexHtml.replace("{{YEAR}}", Integer.toString(Year.now().getValue()));
    }

    private static void banner(int port, Path dbFile, CourtSeed seed, int courts) {
        // Console output stays ASCII on purpose: a Windows console cannot render Arabic RTL,
        // so the Arabic lives in the page and the README, not here.
        StringBuilder sb = new StringBuilder();
        sb.append('\n');
        sb.append("============================================================\n");
        sb.append("  Court registration ").append(VERSION).append("  |  server\n");
        sb.append("------------------------------------------------------------\n");
        sb.append("  Open in a browser:  http://localhost:").append(port).append('\n');
        for (String ip : localAddresses()) {
            sb.append("  From another PC:    http://").append(ip).append(':').append(port).append('\n');
        }
        sb.append("  Database file:      ").append(dbFile).append("   (SQLite, created on first run)\n");
        sb.append("  Courts file:        ").append(seed.file()).append("   (").append(courts).append(" courts)\n");
        sb.append("  Data folder:        ").append(dbFile.getParent()).append('\n');
        sb.append("============================================================\n\n");
        System.out.println(sb);
        System.out.flush();
    }

    private static List<String> localAddresses() {
        List<String> out = new ArrayList<>();
        try {
            for (NetworkInterface nic : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nic.isUp() || nic.isLoopback()) continue;
                for (InetAddress address : Collections.list(nic.getInetAddresses())) {
                    if (address instanceof Inet4Address) {
                        out.add(address.getHostAddress());
                    }
                }
            }
        } catch (Exception ignored) {
            // no addresses to print is not a failure
        }
        return out;
    }

    private static int intArg(String[] args, String name, int fallback) {
        String value = strArg(args, name, null);
        if (value == null) return fallback;
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static int envInt(String name, int fallback) {
        try {
            String value = System.getenv(name);
            return value == null || value.trim().isEmpty() ? fallback : Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String strArg(String[] args, String name, String fallback) {
        for (int i = 0; i < args.length - 1; i++) {
            if (args[i].equals(name)) return args[i + 1];
        }
        for (int i = 0; i < args.length; i++) {
            if (args[i].startsWith(name + "=")) return args[i].substring(name.length() + 1);
        }
        return fallback;
    }

    private static boolean hasFlag(String[] args, String name) {
        for (String arg : args) {
            if (arg.equals(name)) return true;
        }
        return false;
    }
}
