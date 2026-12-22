package com.courts.registry;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the server can honestly learn about a client's network by itself.
 *
 * <p><b>Gateway.</b> The employee's default gateway is the <em>last</em> router on the path before
 * their machine, not the first one. A trace from the server toward the client ends at the client;
 * the hop just before it is the router that owns the client's segment, and that is the address the
 * court's machines use as their default gateway. The first hop, by contrast, is the server's own
 * router and would be identical for every court — a value that looks right and means nothing.
 *
 * <p>If the client sits on the server's own link there are no hops at all between them, and then
 * the server's own default gateway <em>is</em> the client's gateway. That is the only case where
 * the server's default gateway is used.
 *
 * <p>If the trace yields no usable hop, the gateway is stored empty. It is never replaced with the
 * server's default gateway, because for a client on another subnet that value is simply wrong.
 *
 * <p><b>MAC addresses.</b> Neither the court's router MAC nor the employee's device MAC can be
 * learned from this server across a router, so the fields do not exist at all: a plausible wrong
 * value would defeat the point of the column.
 */
public final class NetInfo {

    /** How far the trace may run. Enough for a court a few hops away, short enough to stay quick. */
    private static final int MAX_HOPS = 8;

    private static final Pattern IPV4 = Pattern.compile("^\\d{1,3}(\\.\\d{1,3}){3}$");
    private static final Pattern IPV4_IN_TEXT = Pattern.compile("\\b\\d{1,3}(?:\\.\\d{1,3}){3}\\b");
    private static final long GATEWAY_TTL_MS = 10L * 60L * 1000L;

    private final boolean windows = windowsHost();

    /** -Dnet.os=windows forces the Windows code path, which is how it is tested off Windows. */
    private static boolean windowsHost() {
        String override = System.getProperty("net.os");
        String name = override != null ? override : System.getProperty("os.name", "");
        return name.toLowerCase(Locale.ROOT).contains("win");
    }

    private final Map<String, CachedLookup> lookups = new ConcurrentHashMap<>();

    /** What a registration stores about the network, plus the trace behind it for the console log. */
    public static final class Lookup {
        public final String gateway;
        final List<String> hops;
        final boolean onLink;
        final String note;

        Lookup(String gateway, List<String> hops, boolean onLink, String note) {
            this.gateway = gateway;
            this.hops = hops;
            this.onLink = onLink;
            this.note = note;
        }
    }

    public Lookup lookup(String clientIp) {
        String ip = clientIp == null ? "" : clientIp.trim();
        if (!resolvable(ip)) {
            return log(new Lookup(null, Collections.emptyList(), false, "not a routable IPv4 address"));
        }
        if (isLocalAddress(ip)) {
            return log(new Lookup(null, Collections.emptyList(), true, "the client is this server"));
        }
        CachedLookup cached = lookups.get(ip);
        long now = System.currentTimeMillis();
        if (cached != null && now - cached.at < GATEWAY_TTL_MS) return cached.value;
        Lookup fresh = resolve(ip);
        lookups.put(ip, new CachedLookup(fresh, now));
        return log(fresh);
    }

    private Lookup resolve(String ip) {
        List<String> hops = trace(ip);
        boolean onLink = onLocalLink(ip, hops);

        if (onLink) {
            return new Lookup(defaultGateway(), hops, true,
                    "client is on this server's own link; the server's default gateway is the client's gateway");
        }
        if (hops.isEmpty()) {
            return new Lookup(null, hops, false, "the trace returned no hops; gateway left empty");
        }
        if (gapBeforeClient(hops, ip)) {
            return new Lookup(null, hops, false,
                    "the hop right before the client did not answer, so its router is unknown; gateway left empty");
        }
        String gateway = lastHopBeforeClient(hops, ip);
        return new Lookup(gateway, hops, false, gateway == null
                ? "every hop was the client itself; gateway left empty"
                : "gateway is the last hop before the client");
    }

    private Lookup log(Lookup lookup) {
        StringBuilder sb = new StringBuilder("[net] ");
        sb.append(lookup.gateway == null ? "gateway=-" : "gateway=" + lookup.gateway);
        sb.append("  onLink=").append(lookup.onLink ? "yes" : "no");
        List<String> shown = new ArrayList<>();
        for (String hop : lookup.hops) shown.add(hop.isEmpty() ? "*" : hop);
        sb.append("  hops=").append(shown.isEmpty() ? "[]" : String.join(" > ", shown));
        sb.append("  (").append(lookup.note).append(')');
        System.out.println(sb);
        System.out.flush();
        return lookup;
    }

    // ---------------------------------------------------------------- trace

    private List<String> trace(String ip) {
        List<String> command = windows
                ? Arrays.asList("tracert", "-4", "-d", "-h", Integer.toString(MAX_HOPS), "-w", "600", ip)
                : Arrays.asList("traceroute", "-n", "-q", "1", "-w", "1", "-m", Integer.toString(MAX_HOPS), ip);
        String output = run(command, MAX_HOPS * 1000L + 2000L);
        List<String> hops = new ArrayList<>();
        if (output == null) return hops;
        for (String line : output.split("\\R")) {
            String trimmed = line.trim();
            // A hop line starts with its number; the header and the summary never do.
            if (!trimmed.matches("^\\d+\\s+.*")) continue;
            Matcher matcher = IPV4_IN_TEXT.matcher(trimmed);
            // A hop that did not answer is kept as an empty slot: a gap right before the client
            // means the hop we would have used is unknown, not that the previous one is the gateway.
            hops.add(matcher.find() ? matcher.group() : "");
        }
        return hops;
    }

    /** The last responding hop that is not the client itself. */
    private String lastHopBeforeClient(List<String> hops, String clientIp) {
        for (int i = hops.size() - 1; i >= 0; i--) {
            String hop = hops.get(i);
            if (hop.isEmpty()) continue;
            if (!hop.equals(clientIp) && !isLocalAddress(hop)) return hop;
        }
        return null;
    }

    /**
     * True when the client answered but the hop right before it stayed silent. Then the last
     * answered hop sits above the client's own router, so using it would store a value that looks
     * right and is wrong. The gateway is left empty instead.
     */
    private static boolean gapBeforeClient(List<String> hops, String clientIp) {
        int at = hops.lastIndexOf(clientIp);
        return at > 0 && hops.get(at - 1).isEmpty();
    }

    /**
     * True when the client is on a link this server is directly attached to, so no router sits
     * between the two. On Windows the trace answers it: a one-hop trace to the client itself.
     */
    private boolean onLocalLink(String ip, List<String> hops) {
        if (windows) {
            return hops.size() == 1 && hops.get(0).equals(ip);
        }
        String route = run(Arrays.asList("ip", "route", "get", ip), 2000);
        if (route == null) return false;
        boolean routed = Pattern.compile("\\bvia\\s+\\S+").matcher(route).find();
        return !routed;
    }

    private String defaultGateway() {
        if (windows) {
            // The active-routes table is numeric, so it reads the same on a non-English Windows
            // where the `ipconfig` labels are translated. Line shape:
            //   0.0.0.0          0.0.0.0      192.168.1.1    192.168.1.10     35
            String routes = run(Arrays.asList("route", "print", "-4"), 3000);
            if (routes != null) {
                for (String line : routes.split("\\R")) {
                    String trimmed = line.trim();
                    if (!trimmed.startsWith("0.0.0.0")) continue;
                    List<String> found = new ArrayList<>();
                    Matcher matcher = IPV4_IN_TEXT.matcher(trimmed);
                    while (matcher.find()) found.add(matcher.group());
                    if (found.size() >= 3) return found.get(2);
                }
            }
            String config = run(Arrays.asList("ipconfig"), 3000);
            if (config == null) return null;
            for (String line : config.split("\\R")) {
                if (!line.toLowerCase(Locale.ROOT).contains("gateway")) continue;
                Matcher matcher = IPV4_IN_TEXT.matcher(line);
                if (matcher.find()) return matcher.group();
            }
            return null;
        }
        String route = run(Arrays.asList("ip", "route", "show", "default"), 2000);
        if (route == null) return null;
        Matcher matcher = Pattern.compile("\\bvia\\s+(\\S+)").matcher(route);
        return matcher.find() && IPV4.matcher(matcher.group(1)).matches() ? matcher.group(1) : null;
    }

    // ---------------------------------------------------------------- local

    private static boolean resolvable(String ip) {
        if (ip == null) return false;
        String value = ip.trim();
        if (!IPV4.matcher(value).matches()) return false;
        return !value.startsWith("127.") && !value.equals("0.0.0.0");
    }

    private static boolean isLocalAddress(String ip) {
        return localAddresses().contains(ip);
    }

    private static List<String> localAddresses() {
        List<String> out = new ArrayList<>();
        try {
            for (java.net.NetworkInterface nic : Collections.list(java.net.NetworkInterface.getNetworkInterfaces())) {
                for (java.net.InetAddress address : Collections.list(nic.getInetAddresses())) {
                    if (address instanceof java.net.Inet4Address) {
                        out.add(address.getHostAddress());
                    }
                }
            }
        } catch (Exception ignored) {
            // nothing to compare against
        }
        return out;
    }

    private String run(List<String> command, long timeoutMs) {
        Process process = null;
        try {
            ProcessBuilder builder = new ProcessBuilder(command);
            builder.redirectErrorStream(true);
            process = builder.start();
            Process started = process;
            StringBuilder output = new StringBuilder();
            Thread reader = new Thread(() -> {
                try (InputStream in = started.getInputStream();
                     BufferedReader buffered = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = buffered.readLine()) != null) {
                        output.append(line).append('\n');
                    }
                } catch (Exception ignored) {
                    // a killed process simply yields what it printed
                }
            });
            reader.setDaemon(true);
            reader.start();
            if (!process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                reader.join(500);
            } else {
                reader.join(1000);
            }
            return output.length() == 0 ? null : output.toString();
        } catch (Exception e) {
            if (process != null) process.destroyForcibly();
            return null;
        }
    }

    private static final class CachedLookup {
        final Lookup value;
        final long at;

        CachedLookup(Lookup value, long at) {
            this.value = value;
            this.at = at;
        }
    }

    private static final class Cached {
        final String value;
        final long at;

        Cached(String value, long at) {
            this.value = value;
            this.at = at;
        }
    }
}
