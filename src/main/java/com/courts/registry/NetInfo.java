package com.courts.registry;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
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
        /** The interface the default gateway was read from, when that is how it was found. */
        final String source;

        Lookup(String gateway, List<String> hops, boolean onLink, String note) {
            this(gateway, hops, onLink, note, null);
        }

        Lookup(String gateway, List<String> hops, boolean onLink, String note, String source) {
            this.gateway = gateway;
            this.hops = hops;
            this.onLink = onLink;
            this.note = note;
            this.source = source;
        }
    }

    public Lookup lookup(String clientIp) {
        String ip = clientIp == null ? "" : clientIp.trim();
        boolean here = !ip.isEmpty() && (ip.startsWith("127.") || ip.equals("::1")
                || "0:0:0:0:0:0:0:1".equals(ip) || isLocalAddress(ip));
        if (!resolvable(ip) && !here) {
            return log(new Lookup(null, Collections.emptyList(), false, "not a routable IPv4 address"));
        }
        if (here) {
            // The page was opened on the server's own PC (localhost, or its own LAN address), so
            // the machine the employee is sitting at is this one: its gateway is the server's own.
            Gateway own = defaultGateway();
            return log(new Lookup(own.address, Collections.emptyList(), true,
                    "the client is this server's own machine; its gateway is the server's default gateway",
                    own.source));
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
            Gateway own = defaultGateway();
            return new Lookup(own.address, hops, true,
                    "client is on this server's own link; the server's default gateway is the client's gateway",
                    own.source);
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
        if (lookup.source != null && !lookup.source.isEmpty()) {
            sb.append("  from=").append(lookup.source);
        }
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

    /** A default gateway and the interface it was read from. */
    private static final class Gateway {
        final String address;
        final String source;
        /** The local address of the interface that owns this default route, when known. */
        final String ifaceAddress;

        Gateway(String address, String source) {
            this(address, source, null);
        }

        Gateway(String address, String source, String ifaceAddress) {
            this.address = address;
            this.source = source;
            this.ifaceAddress = ifaceAddress;
        }
    }

    /**
     * Adapter names that never carry a court's default route: Hyper-V / WSL / Docker virtual
     * switches, Radmin and other VPN tunnels, VMware, VirtualBox, TAP/TUN, loopback. A court PC with
     * Radmin or WSL installed has several addresses, and picking the wrong one produces a gateway
     * that is silently wrong for every registration.
     */
    private static final Pattern VIRTUAL_IFACE = Pattern.compile(
            "(?i)(hyper-?v|vethernet|wsl|docker|radmin|tap[- ]|tun[0-9]|tunnel|vmware|virtualbox|"
            + "loopback|zerotier|tailscale|wireguard|openvpn|anyconnect|fortinet|hamachi|neorouter|"
            + "vpn|teredo|isatap|bluetooth|virtual|pseudo)");

    private Gateway defaultGateway() {
        return windows ? windowsDefaultGateway() : unixDefaultGateway();
    }

    /** The server's own default gateway, for the admin page to show as the detected value. */
    public String serverDefaultGateway() {
        Gateway own = defaultGateway();
        return own.address;
    }

    /**
     * The server's own default gateway with the adapter it came from, printed once at startup so
     * he can confirm the gateway on that machine before any court registers.
     */
    public Lookup serverGateway() {
        Gateway own = defaultGateway();
        return new Lookup(own.address, Collections.emptyList(), true,
                "the server's own default gateway; used when the page is opened on this machine",
                own.source);
    }

    private Gateway windowsDefaultGateway() {
        // route print -4 gives one row per default route with its interface address and metric;
        // ipconfig gives the adapter name behind each address. The lowest-metric route on a real
        // adapter wins, so a Radmin or vEthernet adapter never decides the gateway.
        String routes = run(Arrays.asList("route", "print", "-4"), 4000);
        String config = run(Arrays.asList("ipconfig"), 4000);
        Map<String, String> nameByAddress = adapterNames(config);

        Gateway best = null;
        int bestMetric = Integer.MAX_VALUE;
        Gateway fallback = null;
        int fallbackMetric = Integer.MAX_VALUE;
        if (routes != null) {
            for (String line : routes.split("\\R")) {
                String trimmed = line.trim();
                if (!trimmed.startsWith("0.0.0.0")) continue;
                List<String> found = new ArrayList<>();
                Matcher matcher = IPV4_IN_TEXT.matcher(trimmed);
                while (matcher.find()) found.add(matcher.group());
                if (found.size() < 4) continue;
                String gateway = found.get(2);
                String ifaceAddress = found.get(3);
                // The metric is the last number on the row and is not an address, so it is read
                // from the text after the interface address.
                int metric = 0;
                int at = trimmed.lastIndexOf(ifaceAddress);
                if (at >= 0) {
                    Matcher tail = Pattern.compile("(\\d+)\\s*$").matcher(trimmed.substring(at + ifaceAddress.length()));
                    if (tail.find()) {
                        try {
                            metric = Integer.parseInt(tail.group(1));
                        } catch (NumberFormatException ignored) {
                            metric = 0;
                        }
                    }
                }
                String name = nameByAddress.get(ifaceAddress);
                String source = (name == null ? ifaceAddress : name) + " metric " + metric;
                Gateway candidate = new Gateway(gateway, source, ifaceAddress);
                if (metric < fallbackMetric) {
                    fallbackMetric = metric;
                    fallback = candidate;
                }
                boolean virtual = name != null && VIRTUAL_IFACE.matcher(name).find();
                if (virtual) continue;
                if (metric < bestMetric) {
                    bestMetric = metric;
                    best = candidate;
                }
            }
        }
        if (best != null) return best;
        if (fallback != null) return fallback;

        // Last resort: the localised ipconfig line, which only ever has one default gateway.
        if (config != null) {
            for (String line : config.split("\\R")) {
                if (!line.toLowerCase(Locale.ROOT).contains("gateway")) continue;
                Matcher matcher = IPV4_IN_TEXT.matcher(line);
                if (matcher.find()) return new Gateway(matcher.group(), "ipconfig");
            }
        }
        return new Gateway(null, null);
    }

    /** The IPv4 address of one Linux interface, or null. */
    private String addressOfDevice(String dev) {
        String out = run(Arrays.asList("ip", "-4", "-o", "addr", "show", "dev", dev), 2000);
        if (out == null) return null;
        Matcher matcher = IPV4_IN_TEXT.matcher(out);
        return matcher.find() ? matcher.group() : null;
    }

    /**
     * The machine's own LAN address: the address of the interface that carries the default route.
     * Used when a registration arrives over loopback, so the stored device address is something
     * meaningful instead of 127.0.0.1. Falls back to the first non-loopback address.
     */
    public String lanAddress() {
        Gateway own = defaultGateway();
        if (own.ifaceAddress != null && !own.ifaceAddress.isEmpty()) return own.ifaceAddress;
        for (String address : localAddresses()) {
            if (!address.startsWith("127.")) return address;
        }
        return "";
    }

    /** Address to adapter name, from the ipconfig blocks. */
    private static Map<String, String> adapterNames(String ipconfig) {
        Map<String, String> out = new LinkedHashMap<>();
        if (ipconfig == null) return out;
        String header = "";
        for (String raw : ipconfig.split("\\R")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.endsWith(":") && !line.contains(" . ")) {
                header = cleanHeader(line);
                continue;
            }
            if (!line.toLowerCase(Locale.ROOT).contains("ipv4")) continue;
            Matcher matcher = IPV4_IN_TEXT.matcher(line);
            if (matcher.find()) {
                String address = matcher.group();
                if (!out.containsKey(address)) out.put(address, header);
            }
        }
        return out;
    }

    /** "Ethernet adapter vEthernet (WSL):" becomes "vEthernet (WSL)" (the word adapter is localised). */
    private static String cleanHeader(String line) {
        String header = line.substring(0, line.length() - 1).trim();
        int at = header.toLowerCase(Locale.ROOT).lastIndexOf("adapter ");
        if (at >= 0) header = header.substring(at + "adapter ".length()).trim();
        return header;
    }

    private Gateway unixDefaultGateway() {
        String routes = run(Arrays.asList("ip", "route", "show", "default"), 2000);
        if (routes == null) return new Gateway(null, null);
        Gateway best = null;
        Gateway fallback = null;
        for (String line : routes.split("\\R")) {
            String trimmed = line.trim();
            if (!trimmed.startsWith("default")) continue;
            Matcher via = Pattern.compile("\\bvia\\s+(\\S+)").matcher(trimmed);
            if (!via.find() || !IPV4.matcher(via.group(1)).matches()) continue;
            Matcher dev = Pattern.compile("\\bdev\\s+(\\S+)").matcher(trimmed);
            String name = dev.find() ? dev.group(1) : "";
            Gateway candidate = new Gateway(via.group(1), name.isEmpty() ? null : name,
                    name.isEmpty() ? null : addressOfDevice(name));
            if (fallback == null) fallback = candidate;
            if (!name.isEmpty() && VIRTUAL_IFACE.matcher(name).find()) continue;
            best = candidate;
            break;
        }
        return best != null ? best : (fallback != null ? fallback : new Gateway(null, null));
    }

    // ---------------------------------------------------------------- local

    private static boolean resolvable(String ip) {
        if (ip == null) return false;
        String value = ip.trim();
        if (!IPV4.matcher(value).matches()) return false;
        return !value.startsWith("127.") && !value.equals("0.0.0.0");
    }

    static boolean isLocalAddress(String ip) {
        return localAddresses().contains(ip);
    }

    static List<String> localAddresses() {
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
