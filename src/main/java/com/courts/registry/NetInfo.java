package com.courts.registry;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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
 * <p><b>MAC addresses.</b> Only the neighbour table can answer, and it only holds hosts on a link
 * the server is directly attached to. Across a router, neither the court's router MAC nor the
 * employee's device MAC is knowable from here: the fields stay empty. A plausible wrong value would
 * defeat the point, so nothing is guessed, and in particular the server's next-hop MAC is never
 * written as if it were the court's router.
 */
public final class NetInfo {

    /** How far the trace may run. Enough for a court a few hops away, short enough to stay quick. */
    private static final int MAX_HOPS = 8;

    private static final Pattern IPV4 = Pattern.compile("^\\d{1,3}(\\.\\d{1,3}){3}$");
    private static final Pattern IPV4_IN_TEXT = Pattern.compile("\\b\\d{1,3}(?:\\.\\d{1,3}){3}\\b");
    private static final Pattern MAC = Pattern.compile("(?i)([0-9a-f]{2}(?::[0-9a-f]{2}){5})");
    private static final Pattern MAC_DASHES = Pattern.compile("(?i)([0-9a-f]{2}(?:-[0-9a-f]{2}){5})");
    private static final long GATEWAY_TTL_MS = 10L * 60L * 1000L;
    private static final long MAC_TTL_MS = 60L * 1000L;

    private final boolean windows = windowsHost();

    /** -Dnet.os=windows forces the Windows code path, which is how it is tested off Windows. */
    private static boolean windowsHost() {
        String override = System.getProperty("net.os");
        String name = override != null ? override : System.getProperty("os.name", "");
        return name.toLowerCase(Locale.ROOT).contains("win");
    }

    private final Map<String, CachedLookup> lookups = new ConcurrentHashMap<>();
    private final Map<String, Cached> macs = new ConcurrentHashMap<>();

    /** The three values a registration stores, plus the trace behind them for the console log. */
    public static final class Lookup {
        public final String gateway;
        public final String routerMac;
        public final String deviceMac;
        final List<String> hops;
        final boolean onLink;
        final String note;

        Lookup(String gateway, String routerMac, String deviceMac, List<String> hops, boolean onLink, String note) {
            this.gateway = gateway;
            this.routerMac = routerMac;
            this.deviceMac = deviceMac;
            this.hops = hops;
            this.onLink = onLink;
            this.note = note;
        }
    }

    public Lookup lookup(String clientIp) {
        String ip = clientIp == null ? "" : clientIp.trim();
        if (!resolvable(ip)) {
            return log(new Lookup(null, null, null, Collections.emptyList(), false, "not a routable IPv4 address"));
        }
        if (isLocalAddress(ip)) {
            return log(new Lookup(null, null, null, Collections.emptyList(), true, "the client is this server"));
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

        String gateway;
        String note;
        if (onLink) {
            gateway = defaultGateway();
            note = "client is on this server's own link; the server's default gateway is the client's gateway";
        } else if (hops.isEmpty()) {
            gateway = null;
            note = "the trace returned no hops; gateway left empty";
        } else {
            gateway = lastHopBeforeClient(hops, ip);
            note = gateway == null
                    ? "every hop was the client itself; gateway left empty"
                    : "gateway is the last hop before the client";
        }

        String routerMac = null;
        String routerMacNote = "no gateway to look up";
        if (gateway != null) {
            if (gateway.equals(ip) || isLocalAddress(gateway)) {
                routerMacNote = "gateway is the client or this server; no router MAC";
            } else {
                // A neighbour entry exists only for an address on a link this server is attached to,
                // so its presence is the proof that the MAC belongs to that address and not to a
                // next hop somewhere else on the path.
                routerMac = macFor(gateway);
                if (routerMac != null && serverMacs().contains(routerMac)) {
                    routerMac = null;
                    routerMacNote = "neighbour entry was this server's own MAC; ignored";
                } else {
                    routerMacNote = routerMac == null
                            ? "no neighbour entry for the gateway (it is across a router)"
                            : "from the neighbour table";
                }
            }
        }

        String deviceMac = null;
        String deviceMacNote;
        if (!onLink) {
            deviceMacNote = "client is not on a link this server is attached to";
        } else {
            deviceMac = macFor(ip);
            if (deviceMac != null && serverMacs().contains(deviceMac)) {
                deviceMac = null;
                deviceMacNote = "neighbour entry was this server's own MAC; ignored";
            } else {
                deviceMacNote = deviceMac == null ? "no neighbour entry for the client" : "from the neighbour table";
            }
        }

        return new Lookup(gateway, routerMac, deviceMac, hops, onLink,
                note + "; router MAC: " + routerMacNote + "; device MAC: " + deviceMacNote);
    }

    private Lookup log(Lookup lookup) {
        StringBuilder sb = new StringBuilder("[net] ");
        sb.append(lookup.gateway == null ? "gateway=-" : "gateway=" + lookup.gateway);
        sb.append("  routerMac=").append(lookup.routerMac == null ? "-" : lookup.routerMac);
        sb.append("  deviceMac=").append(lookup.deviceMac == null ? "-" : lookup.deviceMac);
        sb.append("  onLink=").append(lookup.onLink ? "yes" : "no");
        sb.append("  hops=").append(lookup.hops.isEmpty() ? "[]" : String.join(" > ", lookup.hops));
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
            if (matcher.find()) {
                hops.add(matcher.group());
            }
        }
        return hops;
    }

    /** The last responding hop that is not the client itself. */
    private String lastHopBeforeClient(List<String> hops, String clientIp) {
        for (int i = hops.size() - 1; i >= 0; i--) {
            String hop = hops.get(i);
            if (!hop.equals(clientIp) && !isLocalAddress(hop)) return hop;
        }
        return null;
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

    // -------------------------------------------------------------------- mac

    private String macFor(String ip) {
        Cached cached = macs.get(ip);
        long now = System.currentTimeMillis();
        if (cached != null && now - cached.at < MAC_TTL_MS) return cached.value;
        String value = resolveMac(ip);
        macs.put(ip, new Cached(value, now));
        return value;
    }

    private String resolveMac(String ip) {
        if (windows) {
            return pickMac(run(Arrays.asList("arp", "-a", ip), 2500), ip);
        }
        String mac = pickMac(run(Arrays.asList("ip", "neigh", "show", ip), 2000), ip);
        if (mac != null) return mac;
        return pickMac(run(Arrays.asList("arp", "-n", ip), 2000), ip);
    }

    private static String pickMac(String output, String ip) {
        if (output == null) return null;
        for (String line : output.split("\\R")) {
            // The exact address as a token: 10.4.0.1 must not match a line about 10.4.0.10.
            if (!line.matches("(?s).*(?<![\\d.])" + Pattern.quote(ip) + "(?![\\d.]).*")) continue;
            String upper = line.toUpperCase(Locale.ROOT);
            if (upper.contains("FAILED") || upper.contains("INCOMPLETE") || upper.contains("NO ARP")) return null;
            Matcher matcher = MAC.matcher(line);
            if (!matcher.find()) {
                matcher = MAC_DASHES.matcher(line);
                if (!matcher.find()) continue;
                return cleanMac(matcher.group().replace('-', ':'));
            }
            return cleanMac(matcher.group());
        }
        return null;
    }

    private static String cleanMac(String mac) {
        String value = mac.toLowerCase(Locale.ROOT);
        if (value.equals("00:00:00:00:00:00") || value.equals("ff:ff:ff:ff:ff:ff")) return null;
        return value;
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

    /** The hardware addresses of this machine's own interfaces, so they are never mistaken for a client's. */
    private static Set<String> serverMacs() {
        Set<String> out = new LinkedHashSet<>();
        try {
            for (java.net.NetworkInterface nic : Collections.list(java.net.NetworkInterface.getNetworkInterfaces())) {
                byte[] hardware = nic.getHardwareAddress();
                if (hardware == null || hardware.length != 6) continue;
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < hardware.length; i++) {
                    if (i > 0) sb.append(':');
                    sb.append(String.format("%02x", hardware[i]));
                }
                out.add(sb.toString());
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
