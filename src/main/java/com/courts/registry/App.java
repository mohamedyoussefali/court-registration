package com.courts.registry;

import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.http.UploadedFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.Year;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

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

    static final String VERSION = "1.7.1";

    private static Db db;
    private static NetInfo net;
    private static CourtSeed courtSeed;
    /** The files the courts sent, kept so the admin can download them again. */
    private static ToolStore toolStore;
    /** The data folder, kept so the admin "re-read the court file" action can go back to disk. */
    private static Path dataDir;
    private static boolean trustProxy;
    private static String indexHtml;

    // ---- admin session state (in memory: a restart logs the admin out, nothing else changes)
    private static final String SESSION_COOKIE = "cr_admin";
    /** Identifies one browser as one device. Set here, read back on every request. */
    private static final String DEVICE_COOKIE = "cr_dev";
    private static final long DEVICE_COOKIE_MS = 10L * 365L * 24L * 60L * 60L * 1000L;
    private static final long SESSION_MS = 12L * 60L * 60L * 1000L;   // 12 hours
    private static final int PAGE_SIZE = 50;
    private static final int MAX_FAILS = 10;                          // per IP
    private static final long FAIL_WINDOW_MS = 5L * 60L * 1000L;
    private static final Map<String, Long> SESSIONS = new ConcurrentHashMap<>();
    /** Hash of this run's admin password. Never stored, never printed; a restart replaces it. */
    private static String adminHash;
    private static final Map<String, Deque<Long>> LOGIN_FAILS = new ConcurrentHashMap<>();

    private static final Map<String, String> ASSET_TYPES = new HashMap<>();
    private static final Map<String, byte[]> ASSETS = new ConcurrentHashMap<>();

    static {
        ASSET_TYPES.put("emblem.png", "image/png");
        ASSET_TYPES.put("watermark.png", "image/png");
        ASSET_TYPES.put("favicon.ico", "image/x-icon");
        ASSET_TYPES.put("jf-flat.woff", "font/woff");
        ASSET_TYPES.put("notie.css", "text/css");
        ASSET_TYPES.put("notie.js", "application/javascript");
        ASSET_TYPES.put("support.css", "text/css");
        ASSET_TYPES.put("support.js", "application/javascript");
    }

    public static void main(String[] args) throws Exception {
        if (System.getProperty("org.slf4j.simpleLogger.defaultLogLevel") == null) {
            System.setProperty("org.slf4j.simpleLogger.defaultLogLevel",
                    System.getenv().getOrDefault("LOG_LEVEL", "warn"));
        }

        int port = intArg(args, "--port", envInt("PORT", 8080));
        dataDir = AppDir.dataDirectory(args);
        trustProxy = hasFlag(args, "--trust-proxy")
                || "true".equalsIgnoreCase(System.getenv().getOrDefault("TRUST_PROXY", "false"));
        Files.createDirectories(dataDir);

        Path dbFile = dataDir.resolve("court-registration.db");
        db = new Db(dbFile);
        net = new NetInfo();
        toolStore = new ToolStore(dataDir);

        CourtSeed seed = CourtSeed.load(dataDir);
        courtSeed = seed;
        AdminView.lastCourtsFile = seed.file().toString();
        int courtCount = seed.apply(db);

        // ---- admin password: fresh for this run, hash only, printed once in the banner
        String adminPassword = Password.random(16);
        adminHash = Password.hash(adminPassword);

        Javalin app = Javalin.create(config -> {
            config.showJavalinBanner = false;
            config.http.defaultContentType = "application/json; charset=utf-8";
            // Identity assets (emblem, JF Flat, notie, the support button) ship inside the jar
            // and are served by the /assets route below.
        });

        app.get("/", ctx -> html(ctx, indexHtml()));
        app.get("/index.html", ctx -> html(ctx, indexHtml()));
        app.get("/health", ctx -> ctx.result("ok"));
        app.get("/assets/{file}", App::asset);
        app.get("/api/courts", ctx -> ctx.json(Collections.singletonMap("courts", db.openCourts())));
        app.get("/api/device", App::deviceState);
        app.post("/api/register", App::register);
        app.get("/api/records.csv", App::recordsCsv);
        app.post("/admin/import", App::adminImport);
        app.get("/admin/export-imported", App::adminExportImported);
        app.get("/admin/tool-file/{id}", App::adminToolFile);
        app.get("/admin/tool-files.zip", App::adminToolFilesZip);

        app.get("/admin", App::adminPage);
        app.post("/admin/login", App::adminLogin);
        app.post("/admin/logout", App::adminLogout);
        app.get("/admin/export.xlsx", App::adminExport);
        app.post("/admin/update", App::adminUpdate);
        app.post("/admin/delete", App::adminDelete);
        app.post("/admin/court", App::adminCourt);
        app.post("/admin/device", App::adminDevice);
        app.post("/admin/update-mode", App::adminUpdateMode);
        app.post("/admin/gateway", App::adminGateway);
        app.post("/admin/gateway-fill", App::adminGatewayFill);
        app.get("/admin/export-courts.xlsx", App::adminExportCourts);

        // If the port is already taken (8080 is often busy on a work laptop), take the next free
        // one and say so. Everything downstream uses the port actually bound.
        int bound = firstFreePort(port, 10);
        if (bound != port) {
            System.out.println("[server] port " + port + " was busy, using " + bound);
        }
        app.start("0.0.0.0", bound);
        banner(bound, dbFile, seed, courtCount, adminPassword);
    }

    // ---------------------------------------------------------------- routes

    private static final int MAX_BATCH = 25;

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

        if (Boolean.TRUE.equals(req.update)) {
            handleUpdate(ctx, req);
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
        if (Boolean.TRUE.equals(court.get("hidden"))) {
            fail(ctx, 409, "court_hidden",
                    "المحكمة دي مش ظاهرة في قائمة التسجيل دلوقتي. حدّث الصفحة واختار محكمة تانية.");
            return;
        }
        if (Boolean.TRUE.equals(court.get("closed"))) {
            fail(ctx, 409, "court_closed",
                    "المحكمة دي اتسجلت بالفعل. حدّث الصفحة، ولو محتاج تسجّل موظف تاني فيها كلّم المسؤول.");
            return;
        }

        boolean batch = req.employees != null && !req.employees.isEmpty();
        List<RegisterRequest.Person> people = new ArrayList<>();
        if (batch) {
            people.addAll(req.employees);
        } else {
            RegisterRequest.Person one = new RegisterRequest.Person();
            one.name = req.name;
            one.phone = req.phone;
            people.add(one);
        }
        if (people.size() > MAX_BATCH) {
            fail(ctx, 400, "too_many", "أقصى عدد موظفين في المرة الواحدة " + MAX_BATCH + ".");
            return;
        }

        // ---- every row first: name, phone, and no repetition inside the same request
        List<String[]> valid = new ArrayList<>();   // name, nameKey, phone
        for (int i = 0; i < people.size(); i++) {
            RegisterRequest.Person person = people.get(i);
            String name = Validation.displayName(person == null ? null : person.name);
            if (name == null) {
                rowFail(ctx, 400, "name_invalid", batch, i,
                        "اكتب اسم الموظف (حرفين على الأقل، وأقل من 80 حرف).", null);
                return;
            }
            String phone = Validation.phone(person.phone);
            if (phone == null) {
                rowFail(ctx, 400, "phone_invalid", batch, i,
                        "رقم الواتساب لازم يكون 11 رقم بالظبط، أرقام إنجليزي من غير مسافات.", name);
                return;
            }
            String nameKey = Validation.nameKey(name);
            for (int j = 0; j < valid.size(); j++) {
                String[] earlier = valid.get(j);
                if (earlier[1].equals(nameKey)) {
                    rowFail(ctx, 409, "duplicate_name", batch, i,
                            "الاسم «" + name + "» مكرر في نفس الطلب مع الصف " + (j + 1) + ".", name);
                    return;
                }
                if (earlier[2].equals(phone)) {
                    rowFail(ctx, 409, "duplicate_phone", batch, i,
                            "رقم الواتساب " + phone + " مكرر في نفس الطلب مع الصف " + (j + 1) + ".", name);
                    return;
                }
            }
            valid.add(new String[]{name, nameKey, phone});
        }

        // ---- then the database: the same rules, and the message names the row
        for (int i = 0; i < valid.size(); i++) {
            String[] person = valid.get(i);
            Map<String, Object> sameName = db.registrationByNameKey(person[1]);
            if (sameName != null) {
                rowFail(ctx, 409, "duplicate_name", batch, i,
                        "الاسم «" + person[0] + "» مسجّل بالفعل في «" + sameName.get("court_name") + "».", person[0]);
                return;
            }
            Map<String, Object> samePhone = db.registrationByPhone(person[2]);
            if (samePhone != null) {
                rowFail(ctx, 409, "duplicate_phone", batch, i,
                        "رقم الواتساب " + person[2] + " مسجّل بالفعل باسم «" + samePhone.get("employee_name") + "».",
                        person[0]);
                return;
            }
        }

        // One registration per machine, and it is a real block: the page is replaced by the
        // «already registered» card and a direct post from that machine is refused here.
        //
        // The machine is its address as this server sees it: on a court LAN each PC has its own
        // private address, so the PCs of one court each register once while the court stays open.
        // The browser token is a second, narrower guard: it stops the same page submitting twice
        // even if the address changes mid-visit, and it can never block a different PC.
        String ip = clientIp(ctx);
        String token = deviceToken(ctx);
        List<String> keys = deviceKeys(ip);
        List<Map<String, Object>> sameIpRows = db.registrationsByAnyDeviceIp(keys);
        Map<String, Object> onDevice = sameIpRows.isEmpty() ? null : sameIpRows.get(sameIpRows.size() - 1);
        Map<String, Object> onToken = db.registrationByToken(token);
        boolean blockedByIp = onDevice != null && !db.deviceReleasedAny(keys);
        boolean blockedByToken = onToken != null && !db.tokenReleased(token);
        boolean blocked = blockedByIp || blockedByToken;
        if (onDevice == null && onToken != null) onDevice = onToken;
        logDevice("register", ip, token, onDevice, blocked, sameIpRows.size(),
                blockedByIp ? "address" : (blockedByToken ? "browser token" : ""));
        String stored = storedAddress(ip);
        if (!stored.equals(ip)) {
            System.out.println("[device] storing " + stored + " instead of " + ip
                    + " (the page was opened on the server's own machine)");
        }
        if (blocked) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("ok", false);
            body.put("code", "device_registered");
            body.put("existingName", onDevice.get("employee_name"));
            body.put("existingCourt", onDevice.get("court_name"));
            body.put("existingAt", onDevice.get("created_at"));
            body.put("message", "الجهاز ده سجّل قبل كده («" + onDevice.get("employee_name")
                    + "» في «" + onDevice.get("court_name")
                    + "»). مش هينفع تسجّل من الجهاز ده تاني؛ كلّم المسؤول لو محتاج.");
            ctx.status(409).json(body);
            return;
        }

        // Everything below is best-effort and logged: a missing tool or a silent network leaves
        // the field empty rather than filling it with something that merely looks plausible.
        String override = gatewayOverride();
        NetInfo.Lookup netLookup = override.isEmpty() ? net.lookup(ip) : null;
        String gateway = override.isEmpty() ? netLookup.gateway : override;
        if (!override.isEmpty()) {
            System.out.println("[net] gateway=" + override
                    + "  from=admin override  (the gateway set by hand in the admin page)");
        }
        String courtName = String.valueOf(court.get("name"));
        String createdAt = OffsetDateTime.now().toString();

        try {
            if (batch) {
                List<Map<String, Object>> records = db.insertBatch(req.courtId, courtName, valid,
                        emptyToNull(gateway), emptyToNull(stored), createdAt, token);
                if (!ip.isEmpty()) db.clearRelease(ip);
                db.clearTokenRelease(token);
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("ok", true);
                body.put("records", records);
                body.put("count", records.size());
                ctx.json(body);
            } else {
                String[] person = valid.get(0);
                Map<String, Object> record = db.insert(req.courtId, courtName, person[0], person[1], person[2],
                        emptyToNull(gateway), emptyToNull(stored), createdAt, token);
                if (!ip.isEmpty()) db.clearRelease(ip);
                db.clearTokenRelease(token);
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("ok", true);
                body.put("record", record);
                ctx.json(body);
            }
        } catch (SQLException e) {
            // A concurrent save may have slipped past the checks above; the unique constraints win,
            // and a batch transaction has already rolled back, so nothing was written.
            String code = batchFailure(valid);
            if (code != null) {
                rowFail(ctx, 409, code, batch, 0,
                        "في صف اتسجل من حد تاني في نفس اللحظة. حدّث الصفحة وحاول تاني.", null);
                return;
            }
            ctx.status(500).json(Collections.singletonMap("ok", false));
            System.err.println("save failed: " + e.getMessage());
        }
    }

    /** Which unique rule the database rejected, so the page can say something useful. */
    private static String batchFailure(List<String[]> people) {
        for (String[] person : people) {
            if (db.registrationByNameKey(person[1]) != null) return "duplicate_name";
            if (db.registrationByPhone(person[2]) != null) return "duplicate_phone";
        }
        return null;
    }

    /**
     * A refusal that points at one row of the request. The page highlights that row; a single
     * employee request gets the plain message it always had.
     */
    private static void rowFail(Context ctx, int status, String code, boolean batch, int index,
                                String message, String name) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ok", false);
        body.put("code", code);
        if (batch) {
            body.put("row", index + 1);
            String who = name == null || name.isBlank() ? "" : " («" + name + "»)";
            body.put("message", "الصف " + (index + 1) + who + ": " + message);
        } else {
            body.put("message", message);
        }
        ctx.status(status).json(body);
    }

    private static void recordsCsv(Context ctx) {
        List<Map<String, Object>> rows = db.all();
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF'); // BOM so Excel opens the Arabic correctly
        sb.append("id,المحكمة,اسم الموظف,رقم الواتساب,آي بي الجهاز,بوابة الشبكة,وقت التسجيل\r\n");
        for (Map<String, Object> r : rows) {
            sb.append(csv(r.get("id"))).append(',')
              .append(csv(r.get("court_name"))).append(',')
              .append(csv(r.get("employee_name"))).append(',')
              .append(csv(r.get("phone"))).append(',')
              .append(csv(r.get("device_ip"))).append(',')
              .append(csv(r.get("router_gateway"))).append(',')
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

    /**
     * Every address one machine may look like from here. The server's own PC is the awkward case:
     * http://localhost:<port> and http://<its LAN address>:<port> are the same machine, so loopback and
     * the machine's own addresses collapse into one key set and the block holds across both.
     */
    /**
     * The device token: set in the browser on first contact and sent back with every later
     * request. Two PCs behind one router reach this server with the same address, so the address
     * alone cannot say whether a machine registered before; the token can. A browser that keeps
     * no cookies simply has no token, and then no registration is ever refused on address alone.
     */
    private static String deviceToken(Context ctx) {
        String token = ctx.cookie(DEVICE_COOKIE);
        if (token != null) {
            token = token.trim();
            if (token.matches("[A-Za-z0-9_-]{20,64}")) return token;
        }
        String fresh = Password.token();
        ctx.header("Set-Cookie", DEVICE_COOKIE + "=" + fresh
                + "; Path=/; HttpOnly; SameSite=Lax; Max-Age=" + (DEVICE_COOKIE_MS / 1000));
        return fresh;
    }

    /** True for an address that cannot be a court LAN address, so NAT sharing is likely. */
    private static boolean isPublicAddress(String ip) {
        if (ip == null || ip.isEmpty()) return false;
        if (ip.startsWith("10.") || ip.startsWith("127.") || ip.startsWith("192.168.")
                || ip.startsWith("169.254.") || ip.startsWith("::1") || ip.startsWith("fc")
                || ip.startsWith("fd") || ip.startsWith("fe80")) return false;
        if (ip.startsWith("172.")) {
            String[] parts = ip.split("\\.");
            if (parts.length > 1) {
                try {
                    int second = Integer.parseInt(parts[1]);
                    return !(second >= 16 && second <= 31);
                } catch (NumberFormatException ignored) {
                    return false;
                }
            }
        }
        return true;
    }

    private static List<String> deviceKeys(String ip) {
        List<String> keys = new ArrayList<>();
        if (ip == null || ip.isEmpty()) return keys;
        keys.add(ip);
        boolean self = ip.startsWith("127.") || ip.equals("::1") || "0:0:0:0:0:0:0:1".equals(ip)
                || NetInfo.isLocalAddress(ip);
        if (self) {
            for (String own : NetInfo.localAddresses()) {
                if (!keys.contains(own)) keys.add(own);
            }
            if (!keys.contains("127.0.0.1")) keys.add("127.0.0.1");
        }
        return keys;
    }

    /** One console line per device check: what identified the device and what it found. */
    private static void logDevice(String where, String ip, String token, Map<String, Object> existing,
                                  boolean blocked, int sameIpRows, String blockedOn) {
        StringBuilder sb = new StringBuilder("[device] ").append(where);
        sb.append("  ip=").append(ip.isEmpty() ? "-" : ip);
        sb.append("  token=").append(token == null || token.isEmpty() ? "no" : "yes");
        // the console stays ASCII: a Windows console cannot render Arabic, so the record number
        // identifies the row instead of the name
        sb.append("  existing=").append(existing == null ? "none" : "#" + existing.get("id"));
        sb.append("  sameIp=").append(sameIpRows);
        sb.append("  blocked=").append(blocked ? "yes" : "no");
        if (blocked && blockedOn != null && !blockedOn.isEmpty()) sb.append("  by=").append(blockedOn);
        if (sameIpRows > 0 && !blocked) {
            sb.append("  (this address is already registered; this is a different browser, allowed)");
        }
        if (isPublicAddress(ip)) {
            sb.append("  (public address: every device behind that NAT shares it and shares this block)");
        }
        System.out.println(sb);
    }

    /**
     * The address stored on the record. A registration made on the server's own machine arrives
     * over loopback, and 127.0.0.1 in the device column says nothing, so the machine's real LAN
     * address is stored instead. A genuine remote client is stored exactly as it arrived.
     */
    private static String storedAddress(String ip) {
        if (ip == null || ip.isEmpty()) return "";
        boolean self = ip.startsWith("127.") || ip.equals("::1") || "0:0:0:0:0:0:0:1".equals(ip)
                || NetInfo.isLocalAddress(ip);
        if (!self) return ip;
        String lan = net.lanAddress();
        return lan == null || lan.isEmpty() ? ip : lan;
    }

    private static String emptyToNull(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    // ------------------------------------------------------------------ admin

    private static boolean isAdmin(Context ctx) {
        String token = ctx.cookie(SESSION_COOKIE);
        if (token == null || token.isEmpty()) return false;
        Long expires = SESSIONS.get(token);
        if (expires == null) return false;
        if (expires < System.currentTimeMillis()) {
            SESSIONS.remove(token);
            return false;
        }
        SESSIONS.put(token, System.currentTimeMillis() + SESSION_MS);
        return true;
    }

    private static void startSession(Context ctx) {
        String token = Password.token();
        SESSIONS.put(token, System.currentTimeMillis() + SESSION_MS);
        ctx.header("Set-Cookie", SESSION_COOKIE + "=" + token
                + "; Path=/; HttpOnly; SameSite=Lax; Max-Age=" + (SESSION_MS / 1000));
    }

    private static void endSession(Context ctx) {
        String token = ctx.cookie(SESSION_COOKIE);
        if (token != null) SESSIONS.remove(token);
        ctx.header("Set-Cookie", SESSION_COOKIE + "=; Path=/; HttpOnly; SameSite=Lax; Max-Age=0");
    }

    private static boolean tooManyFails(String ip) {
        Deque<Long> fails = LOGIN_FAILS.get(ip);
        if (fails == null) return false;
        long cutoff = System.currentTimeMillis() - FAIL_WINDOW_MS;
        synchronized (fails) {
            while (!fails.isEmpty() && fails.peekFirst() < cutoff) fails.pollFirst();
            return fails.size() >= MAX_FAILS;
        }
    }

    private static void recordFail(String ip) {
        Deque<Long> fails = LOGIN_FAILS.computeIfAbsent(ip, key -> new ArrayDeque<>());
        synchronized (fails) {
            fails.addLast(System.currentTimeMillis());
            while (fails.size() > MAX_FAILS + 5) fails.pollFirst();
        }
    }

    private static void adminPage(Context ctx) {
        int year = Year.now().getValue();
        if (!isAdmin(ctx)) {
            html(ctx, AdminView.login(year, null));
            return;
        }
        String q = trimOrNull(ctx.queryParam("q"));
        String phone = digitsOnly(ctx.queryParam("phone"));
        Long courtId = longOrNull(ctx.queryParam("court"));
        String nameKey = q == null ? null : Validation.nameKey(q);
        int total = db.total();
        int filtered = db.count(nameKey, phone, courtId);
        int size = intOrNull(ctx.queryParam("size"), PAGE_SIZE);
        if (size != 25 && size != 50) size = PAGE_SIZE;
        int pages = Math.max(1, (int) Math.ceil(filtered / (double) size));
        int pageNo = Math.min(Math.max(1, intOrNull(ctx.queryParam("page"), 1)), pages);
        List<Map<String, Object>> rows = db.search(nameKey, phone, courtId, size, (pageNo - 1) * size);
        html(ctx, AdminView.page(year, rows, db.courtsWithStatus(), db.toolFiles(), db.summary(), db.releasedIps(),
                db.updateMode(), gatewayOverride(), net.serverDefaultGateway(),
                q == null ? "" : q, phone == null ? "" : phone, courtId,
                filtered, total, pageNo, size, trimOrNull(ctx.queryParam("msg"))));
    }

    private static void adminLogin(Context ctx) {
        int year = Year.now().getValue();
        String ip = ctx.ip() == null ? "" : ctx.ip();
        if (tooManyFails(ip)) {
            ctx.status(429);
            html(ctx, AdminView.login(year, "محاولات دخول كثيرة من الجهاز ده. استنى 5 دقايق وحاول تاني."));
            return;
        }
        String password = ctx.formParam("password");
        if (Password.verify(password, adminHash)) {
            LOGIN_FAILS.remove(ip);
            startSession(ctx);
            ctx.redirect("/admin");
            return;
        }
        recordFail(ip);
        ctx.status(401);
        html(ctx, AdminView.login(year, "كلمة المرور غير صحيحة."));
    }

    private static void adminLogout(Context ctx) {
        endSession(ctx);
        ctx.redirect("/admin");
    }

    /**
     * The files that came back from the court PCs on WhatsApp. One file carries one machine and one
     * or more employees, so it can add several registrations at once. A court or entity that is not
     * in the list yet is created: the system serves more than courts.csv knows about.
     *
     * The file itself is kept as well as the rows read out of it, so the admin can see what the
     * employee actually sent and download the whole batch instead of only the table.
     */
    private static void adminImport(Context ctx) {
        if (!isAdmin(ctx)) {
            ctx.redirect("/admin");
            return;
        }
        List<Map<String, Object>> outcomes = new ArrayList<>();
        int added = 0;
        int rejected = 0;
        int duplicate = 0;
        String receivedAt = OffsetDateTime.now().toString();
        List<UploadedFile> files = ctx.uploadedFiles("files");
        for (UploadedFile file : files) {
            byte[] bytes;
            try {
                bytes = file.content().readAllBytes();
            } catch (IOException e) {
                outcomes.add(outcome(file.filename(), "", "", "", "rejected",
                        "مقدرتش أقرا الملف: " + e.getMessage()));
                rejected++;
                continue;
            }
            if (bytes.length == 0) continue;   // the empty picker that rides along in the same form
            String name = ToolStore.safeName(file.filename());
            String stored = "";
            try {
                stored = toolStore.save(name, bytes);
            } catch (IOException | RuntimeException e) {
                stored = "";
                System.err.println("[import] could not keep the file " + name + ": " + e);
            }

            int fileAdded = 0;
            int fileRejected = 0;
            int fileDuplicate = 0;
            ToolFile parsed = ToolFile.parse(name, bytes);
            if (parsed.tampered) {
                if (parsed.people.isEmpty()) {
                    outcomes.add(tamperedRow(name, parsed, null));
                } else {
                    for (ToolFile.Person person : parsed.people) outcomes.add(tamperedRow(name, parsed, person));
                }
                fileRejected++;
            } else if (!parsed.error.isEmpty()) {
                outcomes.add(outcome(name, parsed.court, "", "", "rejected", parsed.error));
                fileRejected++;
            } else {
                long courtId = -1L;
                boolean courtReady = true;
                try {
                    courtId = db.ensureCourt(parsed.court);
                } catch (RuntimeException e) {
                    outcomes.add(outcome(name, parsed.court, "", "", "rejected",
                            "مقدرتش أضيف المحكمة: " + e.getMessage()));
                    fileRejected++;
                    courtReady = false;
                }
                if (courtReady) {
                    for (ToolFile.Person person : parsed.people) {
                        Map<String, Object> row = outcome(name, parsed.court, person.name, person.phone, "", "");
                        if (!person.error.isEmpty()) {
                            row.put("status", "rejected");
                            row.put("reason", person.error);
                            fileRejected++;
                            outcomes.add(row);
                            continue;
                        }
                        String key = parsed.importKey(person);
                        if (db.importKeyExists(key)) {
                            row.put("status", "duplicate");
                            row.put("reason", "الملف ده اتضاف قبل كده.");
                            fileDuplicate++;
                            outcomes.add(row);
                            continue;
                        }
                        Map<String, Object> sameName = db.registrationByNameKey(Validation.nameKey(person.name));
                        if (sameName != null) {
                            row.put("status", "rejected");
                            row.put("reason", "الاسم مسجّل بالفعل في «" + sameName.get("court_name") + "».");
                            fileRejected++;
                            outcomes.add(row);
                            continue;
                        }
                        Map<String, Object> samePhone = db.registrationByPhone(person.phone);
                        if (samePhone != null) {
                            row.put("status", "rejected");
                            row.put("reason", "الرقم مسجّل بالفعل باسم «" + samePhone.get("employee_name") + "».");
                            fileRejected++;
                            outcomes.add(row);
                            continue;
                        }
                        try {
                            db.insertImported(courtId, parsed.court, person.name.trim(),
                                    Validation.nameKey(person.name), person.phone,
                                    emptyToNull(parsed.gateway), emptyToNull(parsed.deviceIp),
                                    emptyToNull(parsed.mac), emptyToNull(parsed.adapter),
                                    emptyToNull(parsed.computer), emptyToNull(parsed.windows),
                                    name, parsed.taken, receivedAt, key);
                            row.put("status", "added");
                            row.put("reason", "");
                            fileAdded++;
                        } catch (SQLException e) {
                            row.put("status", "rejected");
                            row.put("reason", "قاعدة البيانات رفضت السطر: " + e.getMessage());
                            fileRejected++;
                        }
                        outcomes.add(row);
                    }
                }
            }

            if (!stored.isEmpty()) {
                try {
                    db.insertToolFile(name, stored, bytes.length, ToolStore.sha256(bytes),
                            receivedAt, fileAdded, fileRejected, fileDuplicate, signatureState(parsed));
                } catch (SQLException e) {
                    System.err.println("[import] could not record the file " + name + ": " + e.getMessage());
                }
            }
            added += fileAdded;
            rejected += fileRejected;
            duplicate += fileDuplicate;
        }
        System.out.println("[import] files=" + files.size() + "  added=" + added
                + "  rejected=" + rejected + "  duplicate=" + duplicate);
        html(ctx, AdminView.importResult(Year.now().getValue(), outcomes, added, rejected, duplicate));
    }

    /**
     * A file whose signature does not match: shown with the values it claims, so the admin can see
     * what was changed, and never stored as a registration.
     */
    private static Map<String, Object> tamperedRow(String file, ToolFile parsed, ToolFile.Person person) {
        Map<String, Object> row = outcome(file, parsed.court,
                person == null ? "" : person.name, person == null ? "" : person.phone, "tampered", parsed.error);
        row.put("computer", parsed.computer);
        row.put("ip", parsed.deviceIp);
        row.put("gateway", parsed.gateway);
        row.put("mac", parsed.mac);
        row.put("adapter", parsed.adapter);
        row.put("windows", parsed.windows);
        row.put("taken", parsed.taken);
        row.put("sigFound", parsed.signatureFound);
        row.put("sigExpected", parsed.signatureExpected);
        return row;
    }

    /** How the file's signature stood: good, missing (the older tool), or edited. */
    private static String signatureState(ToolFile parsed) {
        if (parsed.tampered) return "tampered";
        return parsed.signed ? "ok" : "unsigned";
    }

    private static Map<String, Object> outcome(String file, String court, String employee, String phone,
                                               String status, String reason) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("file", file == null ? "" : file);
        row.put("court", court);
        row.put("employee", employee);
        row.put("phone", phone);
        row.put("status", status);
        row.put("reason", reason);
        return row;
    }

    /** Everything that came from the offline tool, as one sheet. */
    private static void adminExportImported(Context ctx) {
        if (!isAdmin(ctx)) {
            ctx.redirect("/admin");
            return;
        }
        List<Map<String, Object>> rows = db.importedRows();
        List<String> headers = List.of("م", "المحكمة / الجهة", "اسم الموظف", "رقم الواتساب", "اسم الكمبيوتر",
                "آي بي الجهاز", "بوابة الشبكة", "MAC الكارت", "كارت الشبكة", "ويندوز",
                "وقت القراءة", "المصدر", "اسم الملف اللي وصل", "تاريخ الاستيراد");
        List<String[]> data = new ArrayList<>();
        int n = 0;
        for (Map<String, Object> r : rows) {
            n++;
            data.add(new String[]{
                    String.valueOf(n),
                    str(r.get("court_name")),
                    str(r.get("employee_name")),
                    str(r.get("phone")),
                    str(r.get("computer")),
                    str(r.get("device_ip")),
                    str(r.get("router_gateway")),
                    str(r.get("device_mac")),
                    str(r.get("adapter")),
                    str(r.get("windows")),
                    AdminView.prettyWhen(str(r.get("created_at"))),
                    "أداة أوفلاين",
                    str(r.get("source_file")),
                    AdminView.prettyWhen(str(r.get("imported_at")))
            });
        }
        byte[] book = Xlsx.build("المستورد", headers, data,
                new int[]{6, 26, 26, 16, 18, 17, 17, 20, 22, 24, 20, 14, 46, 20});
        String stamp = OffsetDateTime.now().toLocalDate().toString();
        ctx.contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        ctx.header("Content-Disposition", "attachment; filename=\"court-registration-imported-" + stamp + ".xlsx\"");
        ctx.result(book);
    }

    /** One file a court sent, exactly as it arrived. */
    private static void adminToolFile(Context ctx) {
        if (!isAdmin(ctx)) {
            ctx.redirect("/admin");
            return;
        }
        long id;
        try {
            id = Long.parseLong(ctx.pathParam("id"));
        } catch (NumberFormatException e) {
            ctx.status(404).result("مش موجود");
            return;
        }
        Map<String, Object> row = db.toolFile(id);
        if (row == null) {
            ctx.status(404).result("مش موجود");
            return;
        }
        byte[] bytes;
        try {
            bytes = toolStore.read(String.valueOf(row.get("stored_name")));
        } catch (IOException e) {
            ctx.status(404).result("الملف نفسه مش موجود على السيرفر");
            return;
        }
        String name = String.valueOf(row.get("file_name"));
        ctx.contentType("text/plain; charset=utf-8");
        ctx.header("Content-Disposition", "attachment; filename=\"tool-file-" + id + ".txt\"; filename*=UTF-8''"
                + urlEncode(name));
        ctx.result(bytes);
    }

    /** Every file a court sent, in one zip the admin can keep. */
    private static void adminToolFilesZip(Context ctx) {
        if (!isAdmin(ctx)) {
            ctx.redirect("/admin");
            return;
        }
        List<Map<String, Object>> rows = db.toolFiles();
        if (rows.isEmpty()) {
            ctx.redirect("/admin?msg=no_tool_files");
            return;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Set<String> used = new HashSet<>();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (Map<String, Object> row : rows) {
                byte[] bytes;
                try {
                    bytes = toolStore.read(String.valueOf(row.get("stored_name")));
                } catch (IOException e) {
                    continue;
                }
                String entry = String.valueOf(row.get("file_name"));
                String unique = entry;
                int n = 2;
                while (!used.add(unique)) {
                    int dot = entry.lastIndexOf('.');
                    unique = dot > 0 ? entry.substring(0, dot) + " (" + n + ")" + entry.substring(dot)
                            : entry + " (" + n + ")";
                    n++;
                }
                zip.putNextEntry(new ZipEntry(unique));
                zip.write(bytes);
                zip.closeEntry();
            }
        } catch (IOException e) {
            ctx.status(500).result("مقدرتش أجهّز الملف المضغوط");
            return;
        }
        String stamp = OffsetDateTime.now().toLocalDate().toString();
        ctx.contentType("application/zip");
        ctx.header("Content-Disposition", "attachment; filename=\"tool-files-" + stamp + ".zip\"");
        ctx.result(out.toByteArray());
    }

    private static String urlEncode(String value) {
        try {
            return URLEncoder.encode(value == null ? "" : value, "UTF-8").replace("+", "%20");
        } catch (Exception e) {
            return "file.txt";
        }
    }

    private static void adminExport(Context ctx) {
        if (!isAdmin(ctx)) {
            ctx.redirect("/admin");
            return;
        }
        boolean filteredOnly = "filtered".equals(ctx.queryParam("scope"));
        List<Map<String, Object>> rows;
        String suffix;
        if (filteredOnly) {
            String q = trimOrNull(ctx.queryParam("q"));
            String phone = digitsOnly(ctx.queryParam("phone"));
            Long courtId = longOrNull(ctx.queryParam("court"));
            rows = db.search(q == null ? null : Validation.nameKey(q), phone, courtId, 1_000_000, 0);
            suffix = "-filtered";
        } else {
            rows = db.all();
            suffix = "";
        }
        List<String> headers = AdminView.COLUMNS;
        List<String[]> data = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            data.add(new String[]{
                    String.valueOf(r.get("id")),
                    str(r.get("court_name")),
                    str(r.get("employee_name")),
                    str(r.get("phone")),
                    str(r.get("device_ip")),
                    str(r.get("router_gateway")),
                    AdminView.prettyWhen(str(r.get("created_at")))
            });
        }
        byte[] book = Xlsx.build("المسجلين", headers, data, new int[]{6, 26, 26, 16, 17, 17, 20});
        String stamp = OffsetDateTime.now().toLocalDate().toString();
        ctx.contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        ctx.header("Content-Disposition",
                "attachment; filename=\"court-registrations" + suffix + "-" + stamp + ".xlsx\"");
        ctx.result(book);
    }

    private static void adminUpdate(Context ctx) {
        if (!isAdmin(ctx)) {
            ctx.redirect("/admin");
            return;
        }
        long id = longOrNull(ctx.formParam("id"), -1);
        Long courtId = longOrNull(ctx.formParam("court"));
        Map<String, Object> court = courtId == null ? null : db.court(courtId);
        String name = Validation.displayName(ctx.formParam("name"));
        String phone = Validation.phone(ctx.formParam("phone"));
        String message;
        if (id <= 0 || court == null || name == null || phone == null) {
            message = "invalid";
        } else {
            String nameKey = Validation.nameKey(name);
            try {
                message = db.update(id, courtId, String.valueOf(court.get("name")), name, nameKey, phone)
                        ? "updated" : "notfound";
            } catch (SQLException e) {
                Map<String, Object> byName = db.registrationByNameKey(nameKey);
                Map<String, Object> byPhone = db.registrationByPhone(phone);
                message = byName != null ? "dup_name" : (byPhone != null ? "dup_phone" : "invalid");
            }
        }
        redirectBack(ctx, ctx.formParam("back"), message);
    }

    private static void adminDelete(Context ctx) {
        if (!isAdmin(ctx)) {
            ctx.redirect("/admin");
            return;
        }
        long id = longOrNull(ctx.formParam("id"), -1);
        boolean deleted = id > 0 && db.delete(id);
        redirectBack(ctx, ctx.formParam("back"), deleted ? "deleted" : "notfound");
    }

    /**
     * What this machine sees on load. Three states:
     *  - nothing yet: the normal form;
     *  - already registered, update mode off: the «already registered» card, no form;
     *  - already registered, update mode on: the form again, filled with this machine's own record.
     */
    private static void deviceState(Context ctx) {
        String ip = clientIp(ctx);
        String token = deviceToken(ctx);
        List<String> keys = deviceKeys(ip);
        List<Map<String, Object>> rows = db.registrationsByAnyDeviceIp(keys);
        boolean blockedByIp = !rows.isEmpty() && !db.deviceReleasedAny(keys);
        boolean blockedByToken = false;
        if (rows.isEmpty()) {
            rows = db.registrationsByToken(token);
            blockedByToken = !rows.isEmpty() && !db.tokenReleased(token);
        }
        boolean blocked = blockedByIp || blockedByToken;
        logDevice("load", ip, token, rows.isEmpty() ? null : rows.get(rows.size() - 1), blocked, rows.size(),
                blockedByIp ? "address" : (blockedByToken ? "browser token" : ""));
        boolean updateMode = db.updateMode();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("registered", blocked);
        body.put("updateMode", updateMode);
        if (!rows.isEmpty()) {
            Map<String, Object> first = rows.get(0);
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("court", first.get("court_name"));
            out.put("court_id", first.get("court_id"));
            out.put("employee", first.get("employee_name"));
            out.put("created_at", first.get("created_at"));
            out.put("count", rows.size());
            body.put("record", out);
        }
        if (blocked && updateMode) {
            List<Map<String, Object>> people = new ArrayList<>();
            for (Map<String, Object> row : rows) {
                Map<String, Object> person = new LinkedHashMap<>();
                person.put("name", row.get("employee_name"));
                person.put("phone", row.get("phone"));
                people.add(person);
            }
            body.put("employees", people);
        }
        ctx.json(body);
    }

    /**
     * Update mode save: this machine's own rows are updated in place, a new name is added to the
     * same court, and the name and phone rules still hold everywhere. Nothing here can create a
     * second record for the same machine: the rows are found by name among its own records.
     */
    private static void handleUpdate(Context ctx, RegisterRequest req) {
        if (!db.updateMode()) {
            fail(ctx, 409, "update_closed",
                    "وضع التحديث مقفول دلوقتي. كلّم المسؤول لو محتاج تعدّل بياناتك.");
            return;
        }
        String ip = clientIp(ctx);
        String token = deviceToken(ctx);
        List<Map<String, Object>> existing = db.registrationsByAnyDeviceIp(deviceKeys(ip));
        if (existing.isEmpty()) existing = db.registrationsByToken(token);
        logDevice("update", ip, token, existing.isEmpty() ? null : existing.get(existing.size() - 1),
                !existing.isEmpty(), existing.size(), existing.isEmpty() ? "" : "address");
        if (existing.isEmpty()) {
            fail(ctx, 409, "device_not_registered",
                    "الجهاز ده مفيهوش تسجيل، فمفيش حاجة تتعدّل. سجّل من الأول.");
            return;
        }

        boolean batch = req.employees != null && !req.employees.isEmpty();
        List<RegisterRequest.Person> people = new ArrayList<>();
        if (batch) {
            people.addAll(req.employees);
        } else {
            RegisterRequest.Person one = new RegisterRequest.Person();
            one.name = req.name;
            one.phone = req.phone;
            people.add(one);
        }
        if (people.size() > MAX_BATCH) {
            fail(ctx, 400, "too_many", "أقصى عدد موظفين في المرة الواحدة " + MAX_BATCH + ".");
            return;
        }

        Map<String, Long> ownIds = new LinkedHashMap<>();
        for (Map<String, Object> row : existing) {
            // the key is derived from the name the same way the unique index does it
            ownIds.put(Validation.nameKey(str(row.get("employee_name"))), ((Number) row.get("id")).longValue());
        }

        List<String[]> valid = new ArrayList<>();
        for (int i = 0; i < people.size(); i++) {
            RegisterRequest.Person person = people.get(i);
            String name = Validation.displayName(person == null ? null : person.name);
            if (name == null) {
                rowFail(ctx, 400, "name_invalid", batch, i,
                        "اكتب اسم الموظف (حرفين على الأقل، وأقل من 80 حرف).", null);
                return;
            }
            String phone = Validation.phone(person.phone);
            if (phone == null) {
                rowFail(ctx, 400, "phone_invalid", batch, i,
                        "رقم الواتساب لازم يكون 11 رقم بالظبط، أرقام إنجليزي من غير مسافات.", name);
                return;
            }
            String nameKey = Validation.nameKey(name);
            for (int j = 0; j < valid.size(); j++) {
                String[] earlier = valid.get(j);
                if (earlier[1].equals(nameKey)) {
                    rowFail(ctx, 409, "duplicate_name", batch, i,
                            "الاسم «" + name + "» مكرر في نفس الطلب مع الصف " + (j + 1) + ".", name);
                    return;
                }
                if (earlier[2].equals(phone)) {
                    rowFail(ctx, 409, "duplicate_phone", batch, i,
                            "رقم الواتساب " + phone + " مكرر في نفس الطلب مع الصف " + (j + 1) + ".", name);
                    return;
                }
            }
            // The name may only be one of this machine's own, otherwise it is someone else's.
            if (!ownIds.containsKey(nameKey)) {
                Map<String, Object> other = db.registrationByNameKey(nameKey);
                if (other != null) {
                    rowFail(ctx, 409, "duplicate_name", batch, i,
                            "الاسم «" + name + "» مسجّل بالفعل في «" + other.get("court_name") + "».", name);
                    return;
                }
            }
            // The phone may stay on the row being updated, but it may not move to another row.
            Map<String, Object> samePhone = db.registrationByPhone(phone);
            if (samePhone != null) {
                long owner = ((Number) samePhone.get("id")).longValue();
                Long mine = ownIds.get(nameKey);
                if (mine == null || owner != mine) {
                    rowFail(ctx, 409, "duplicate_phone", batch, i,
                            "رقم الواتساب " + phone + " مسجّل بالفعل باسم «"
                                    + samePhone.get("employee_name") + "».", name);
                    return;
                }
            }
            valid.add(new String[]{name, nameKey, phone});
        }

        long courtId = ((Number) existing.get(0).get("court_id")).longValue();
        String courtName = str(existing.get(0).get("court_name"));
        String override = gatewayOverride();
        NetInfo.Lookup netLookup = override.isEmpty() ? net.lookup(ip) : null;
        String gateway = override.isEmpty() ? netLookup.gateway : override;
        try {
            List<Map<String, Object>> records = db.applyDeviceUpdate(courtId, courtName, ip,
                    emptyToNull(gateway), OffsetDateTime.now().toString(), valid);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("ok", true);
            body.put("updated", true);
            body.put("records", records);
            body.put("count", records.size());
            ctx.json(body);
        } catch (Exception e) {
            fail(ctx, 409, "update_failed",
                    "تعذر حفظ التعديل، في تعارض في الاسم أو الرقم. راجع البيانات وحاول تاني.");
        }
    }

    /**
     * Every change to the court list, from the admin page: open or close a court for registration,
     * show or hide it in the dropdown, add, rename, delete, and re-read courts.csv.
     */
    private static void adminCourt(Context ctx) {
        if (!isAdmin(ctx)) {
            ctx.redirect("/admin");
            return;
        }
        long id = longOrNull(ctx.formParam("id"), -1);
        String action = ctx.formParam("action");
        String message;
        if ("add".equals(action)) {
            String name = courtName(ctx);
            if (name == null) {
                message = "court_noname";
            } else {
                message = db.addCourt(name) == null ? "court_exists" : "court_added";
            }
        } else if ("reload".equals(action)) {
            try {
                // Read the file again, now: the copy loaded at startup is a snapshot, and the whole
                // point of this button is to pick up an edit made after the program started.
                CourtSeed fresh = CourtSeed.load(dataDir);
                courtSeed = fresh;
                AdminView.lastCourtsFile = fresh.file().toString();
                int[] r = db.syncCourts(fresh.names());
                System.out.println("[courts] re-read " + fresh.file() + "  names=" + fresh.names().size()
                        + "  added=" + r[0] + "  kept=" + r[1] + "  removed=" + r[2] + "  heldBack=" + r[3]);
                message = "court_reloaded." + r[0] + "." + r[2] + "." + r[3];
            } catch (Exception e) {
                System.out.println("[courts] could not re-read the court file: " + e.getMessage());
                message = "court_reload_failed";
            }
        } else if (id <= 0 || action == null || db.court(id) == null) {
            message = "notfound";
        } else if ("open".equals(action)) {
            db.setCourtClosed(id, false);
            message = "court_opened";
        } else if ("close".equals(action)) {
            db.setCourtClosed(id, true);
            message = "court_closed";
        } else if ("hide".equals(action)) {
            db.setCourtHidden(id, true);
            message = "court_hidden";
        } else if ("show".equals(action)) {
            db.setCourtHidden(id, false);
            message = "court_shown";
        } else if ("rename".equals(action)) {
            String name = courtName(ctx);
            if (name == null) {
                message = "court_noname";
            } else {
                message = db.renameCourt(id, name) ? "court_renamed" : "court_exists";
            }
        } else if ("delete".equals(action)) {
            String result = db.deleteCourt(id);
            message = "deleted".equals(result) ? "court_deleted"
                    : ("has_records".equals(result) ? "court_has_records" : "notfound");
        } else {
            message = "notfound";
        }
        redirectBack(ctx, ctx.formParam("back"), message);
    }

    /** Lets one machine register again, chosen from a record it already made. */
    private static void adminDevice(Context ctx) {
        if (!isAdmin(ctx)) {
            ctx.redirect("/admin");
            return;
        }
        long id = longOrNull(ctx.formParam("id"), -1);
        Map<String, Object> record = id <= 0 ? null : db.registrationById(id);
        String message;
        if (record == null) {
            message = "notfound";
        } else {
            String ip = str(record.get("device_ip")).trim();
            String token = db.deviceTokenOf(id);
            if (ip.isEmpty() && token.isEmpty()) {
                message = "device_norelease";
            } else {
                // Both guards are cleared together, so a released machine really can register
                // again whichever of the two was holding it.
                if (!ip.isEmpty()) db.releaseDevice(ip);
                if (!token.isEmpty()) db.releaseToken(token);
                System.out.println("[device] release  record=" + id + "  ip=" + ip
                        + "  token=" + (token.isEmpty() ? "no" : "yes"));
                message = "device_released";
            }
        }
        redirectBack(ctx, ctx.formParam("back"), message);
    }

    /** The gateway typed into the admin page, or empty when the automatic value is used. */
    private static String gatewayOverride() {
        String value = db.setting("gateway_override", "");
        return value == null ? "" : value.trim();
    }

    private static void adminGateway(Context ctx) {
        if (!isAdmin(ctx)) {
            ctx.redirect("/admin");
            return;
        }
        String value = trimOrNull(ctx.formParam("value"));
        String message;
        if (value == null) {
            db.setSetting("gateway_override", "");
            message = "gateway_auto";
        } else if (!value.matches("^\\d{1,3}(\\.\\d{1,3}){3}$")) {
            message = "gateway_invalid";
        } else {
            db.setSetting("gateway_override", value);
            message = "gateway_saved";
        }
        redirectBack(ctx, ctx.formParam("back"), message);
    }

    /** Writes the current gateway (override or detected) onto every record that has none. */
    private static void adminGatewayFill(Context ctx) {
        if (!isAdmin(ctx)) {
            ctx.redirect("/admin");
            return;
        }
        String value = gatewayOverride();
        if (value.isEmpty()) value = net.serverDefaultGateway();
        int changed = value == null || value.isEmpty() ? 0 : db.fillEmptyGateways(value);
        System.out.println("[net] gateway backfill=" + (value == null ? "-" : value) + " rows=" + changed);
        redirectBack(ctx, ctx.formParam("back"), "gateway_filled." + changed);
    }

    /** One row per court that has registrations: the whole picture in one sheet. */
    private static void adminExportCourts(Context ctx) {
        if (!isAdmin(ctx)) {
            ctx.redirect("/admin");
            return;
        }
        List<String> headers = List.of("م", "المحكمة", "عدد الموظفين", "الموظفون", "أرقام الواتساب",
                "بوابة الشبكة", "آي بي الجهاز", "وقت آخر تسجيل");
        List<String[]> rows = new ArrayList<>();
        int index = 1;
        for (Map<String, Object> c : db.courtsWithStatus()) {
            long id = ((Number) c.get("id")).longValue();
            List<Map<String, Object>> records = db.search(null, null, id, 1_000_000, 0);
            if (records.isEmpty()) continue;
            StringBuilder names = new StringBuilder();
            StringBuilder phones = new StringBuilder();
            StringBuilder gateways = new StringBuilder();
            StringBuilder devices = new StringBuilder();
            String last = "";
            for (Map<String, Object> r : records) {
                if (names.length() > 0) {
                    names.append(" / ");
                    phones.append(" / ");
                }
                names.append(str(r.get("employee_name")));
                phones.append(str(r.get("phone")));
                String gw = str(r.get("router_gateway"));
                if (!gw.isEmpty() && gateways.indexOf(gw) < 0) {
                    if (gateways.length() > 0) gateways.append(" / ");
                    gateways.append(gw);
                }
                String dev = str(r.get("device_ip"));
                if (!dev.isEmpty() && devices.indexOf(dev) < 0) {
                    if (devices.length() > 0) devices.append(" / ");
                    devices.append(dev);
                }
                last = str(r.get("created_at"));
            }
            rows.add(new String[]{String.valueOf(index++), str(c.get("name")),
                    String.valueOf(records.size()), names.toString(), phones.toString(),
                    gateways.length() == 0 ? "" : gateways.toString(),
                    devices.toString(), AdminView.prettyWhen(last)});
        }
        byte[] bytes = Xlsx.build("المحاكم المسجلة", headers, rows, new int[]{6, 34, 12, 40, 40, 20, 20, 20});
        String stamp = java.time.LocalDate.now().toString();
        ctx.header("Content-Disposition", "attachment; filename=\"courts-" + stamp + ".xlsx\"");
        ctx.contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        ctx.result(bytes);
    }

    /** The switch that opens the form again on machines that already registered. */
    private static void adminUpdateMode(Context ctx) {
        if (!isAdmin(ctx)) {
            ctx.redirect("/admin");
            return;
        }
        String value = ctx.formParam("value");
        boolean on = "1".equals(value);
        db.setUpdateMode(on);
        redirectBack(ctx, ctx.formParam("back"), on ? "update_mode_on" : "update_mode_off");
    }

    /** A court name typed in the admin page: trimmed, length-checked, null when unusable. */
    private static String courtName(Context ctx) {
        String name = trimOrNull(ctx.formParam("name"));
        if (name == null || name.length() > 120) return null;
        return name;
    }

    private static void redirectBack(Context ctx, String back, String message) {
        String safe = back == null ? "" : back.replaceAll("[^A-Za-z0-9%=&._-]", "");
        StringBuilder target = new StringBuilder("/admin");
        if (!safe.isEmpty()) target.append('?').append(safe);
        target.append(target.indexOf("?") >= 0 ? '&' : '?').append("msg=").append(message);
        ctx.redirect(target.toString());
    }

    private static String str(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static String trimOrNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** Keeps digits only, converting Arabic-Indic and Persian digits, for the phone filter. */
    private static String digitsOnly(String value) {
        if (value == null) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= '\u0660' && c <= '\u0669') sb.append((char) ('0' + (c - '\u0660')));
            else if (c >= '\u06F0' && c <= '\u06F9') sb.append((char) ('0' + (c - '\u06F0')));
            else if (c >= '0' && c <= '9') sb.append(c);
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    private static Long longOrNull(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static long longOrNull(String value, long fallback) {
        Long parsed = longOrNull(value);
        return parsed == null ? fallback : parsed;
    }

    private static int intOrNull(String value, int fallback) {
        if (value == null || value.isBlank()) return fallback;
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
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

    /** The first port at or after {@code start} that can be bound, so a busy port never stops it. */
    private static int firstFreePort(int start, int span) {
        for (int i = 0; i <= span; i++) {
            try (java.net.ServerSocket probe = new java.net.ServerSocket()) {
                probe.setReuseAddress(true);
                probe.bind(new java.net.InetSocketAddress("0.0.0.0", start + i));
                return start + i;
            } catch (Exception busy) {
                // try the next one
            }
        }
        return start;
    }

    private static void banner(int port, Path dbFile, CourtSeed seed, int courts, String adminPassword) {
        NetInfo.Lookup own = net.serverGateway();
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
        sb.append("  Admin page:         http://localhost:").append(port).append("/admin\n");
        sb.append("  Courts file:        ").append(seed.file()).append("   (").append(courts).append(" courts)\n");
        sb.append("  Server gateway:     ").append(own.gateway == null ? "- (not detected)" : own.gateway);
        if (own.source != null && !own.source.isEmpty()) sb.append("   from ").append(own.source);
        sb.append("\n");
        sb.append("                      (this PC; a court PC prints its own [net] line when it registers)\n");
        sb.append("  Schema version:     ").append(db.schemaVersion())
          .append("   (").append(db.migrationsApplied()).append(" migration(s) applied on this start)\n");
        sb.append("  Data folder:        ").append(dbFile.getParent()).append('\n');
        sb.append("------------------------------------------------------------\n");
        sb.append("  Admin password for this run (it changes on every start):\n");
        sb.append("      ").append(adminPassword).append('\n');
        sb.append("  Write it down now. Only its hash is kept, in memory.\n");
        sb.append("============================================================\n\n");
        System.out.println(sb);
        // The same shape a court PC prints when it registers, so one grep finds the gateway
        // on the server at startup too.
        System.out.println("[net] gateway=" + (own.gateway == null ? "-" : own.gateway)
                + "  from=" + (own.source == null || own.source.isEmpty() ? "-" : own.source)
                + "  (the server's own default route)");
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
