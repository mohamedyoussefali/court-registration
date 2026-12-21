package com.courts.registry;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the server can learn about a client's network by itself.
 *
 * Gateway: the first hop of a traceroute the server runs toward the client IP. When the client is
 * on the server's own subnet there is no hop between them (the first hop is the client itself), so
 * the LAN's router — the server's own default gateway — is used instead. Linux can answer the same
 * question faster from `ip route get`; that is checked first.
 *
 * MAC addresses: the server's neighbour table (`ip neigh`, or `arp -a` on Windows). Entries only
 * exist for hosts the server has talked to on the same link, so a routed client legitimately has
 * no device MAC. Every lookup may come back empty; nothing here throws.
 */
public final class NetInfo {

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
    private final Map<String, Cached> gateways = new ConcurrentHashMap<>();
    private final Map<String, Cached> macs = new ConcurrentHashMap<>();

    public String gatewayFor(String ip) {
        if (!resolvable(ip)) return null;
        Cached cached = gateways.get(ip);
        long now = System.currentTimeMillis();
        if (cached != null && now - cached.at < GATEWAY_TTL_MS) return cached.value;
        String value = resolveGateway(ip);
        gateways.put(ip, new Cached(value, now));
        return value;
    }

    public String macFor(String ip) {
        if (!resolvable(ip)) return null;
        Cached cached = macs.get(ip);
        long now = System.currentTimeMillis();
        if (cached != null && now - cached.at < MAC_TTL_MS) return cached.value;
        String value = resolveMac(ip);
        macs.put(ip, new Cached(value, now));
        return value;
    }

    // ---------------------------------------------------------------- gateway

    private String resolveGateway(String ip) {
        if (!windows) {
            String route = run(Arrays.asList("ip", "route", "get", ip), 2000);
            if (route != null) {
                Matcher via = Pattern.compile("\\bvia\\s+(\\S+)").matcher(route);
                if (via.find() && IPV4.matcher(via.group(1)).matches()) {
                    return via.group(1);
                }
            }
        }
        String hop = firstHop(ip);
        if (hop != null && !hop.equals(ip) && !isLocalAddress(hop)) {
            return hop;
        }
        return defaultGateway();
    }

    private String firstHop(String ip) {
        List<String> command = windows
                ? Arrays.asList("tracert", "-4", "-d", "-h", "2", "-w", "600", ip)
                : Arrays.asList("traceroute", "-n", "-q", "1", "-w", "1", "-m", "2", ip);
        String output = run(command, 6000);
        if (output == null) return null;
        for (String line : output.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            if (!trimmed.matches("^\\d+\\s+.*")) continue;
            Matcher matcher = IPV4_IN_TEXT.matcher(trimmed);
            while (matcher.find()) {
                String candidate = matcher.group();
                if (!candidate.equals(ip) && !isLocalAddress(candidate)) {
                    return candidate;
                }
            }
        }
        return null;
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
            if (!line.contains(ip)) continue;
            String upper = line.toUpperCase(Locale.ROOT);
            if (upper.contains("FAILED") || upper.contains("INCOMPLETE")) return null;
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

    // ---------------------------------------------------------------- process

    private static boolean resolvable(String ip) {
        if (ip == null) return false;
        String value = ip.trim();
        if (!IPV4.matcher(value).matches()) return false;
        return !value.startsWith("127.") && !value.equals("0.0.0.0");
    }

    private static boolean isLocalAddress(String ip) {
        for (String local : localAddresses()) {
            if (local.equals(ip)) return true;
        }
        return false;
    }

    private static List<String> localAddresses() {
        List<String> out = new ArrayList<>();
        try {
            for (java.net.NetworkInterface nic : java.util.Collections.list(java.net.NetworkInterface.getNetworkInterfaces())) {
                for (java.net.InetAddress address : java.util.Collections.list(nic.getInetAddresses())) {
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

    private static final class Cached {
        final String value;
        final long at;

        Cached(String value, long at) {
            this.value = value;
            this.at = at;
        }
    }
}
