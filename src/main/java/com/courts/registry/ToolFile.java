package com.courts.registry;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * One file produced by the offline tool that runs on a court PC.
 *
 * The file is a short two-column text: one {@code key = value} per line, in Arabic so the employee
 * can read it back. One file carries the machine's facts once and then one or more employees, each
 * with a name and a phone:
 *
 * <pre>
 * المحكمة = شمال القاهرة
 * الكمبيوتر = COURT-PC-07
 * الموظف 1 = ...
 * الواتساب 1 = 01...
 * الموظف 2 = ...
 * الواتساب 2 = 01...
 * </pre>
 *
 * The keys may also arrive in English, and the encoding may be UTF-8 with or without a BOM (the
 * PowerShell path) or UTF-16 with a BOM (the VBScript path, which writes with the Windows Unicode
 * text writer). Nothing is guessed: a missing or wrong value is refused with its reason rather
 * than filled with something that merely looks plausible.
 */
final class ToolFile {

    /** One employee row in the file. */
    static final class Person {
        String name = "";
        String phone = "";
        String error = "";
        int index = 1;
    }

    /**
     * The key the tool signs with. It ships inside the tool as well, so this catches an edited
     * value, not somebody who goes looking for the key.
     */
    private static final String SIGN_KEY_HEX = "055a3fb2850071004b7e69aab291aa0314af068bd1e0cd68fa8b65f06755ee1a";

    String fileName = "";
    /** True when the file carried a signature, and false for the files of the older tool. */
    boolean signed = false;
    /** True when the signature did not match: the file was edited after the tool wrote it. */
    boolean tampered = false;
    /** The signature the file carries, and the one this build expects for its payload. */
    String signatureFound = "";
    String signatureExpected = "";
    String court = "";
    String computer = "";
    String deviceIp = "";
    String gateway = "";
    String adapter = "";
    String adapterDesc = "";
    String mac = "";
    String windows = "";
    String taken = "";
    String toolVersion = "";
    String error = "";
    final List<Person> people = new ArrayList<>();

    static ToolFile parse(String fileName, byte[] bytes) {
        ToolFile out = new ToolFile();
        out.fileName = ToolStore.safeName(fileName);

        String body = decode(bytes);
        String firstLine = firstLine(body);
        if (firstLine != null && firstLine.startsWith("سجل-")) {
            String encoded = taggedLine(body, "B:");
            String signature = taggedLine(body, "T:");
            if (encoded == null || signature == null) {
                out.error = "الملف ناقص: مش لاقي البيانات أو التوقيع جواه.";
                return out;
            }
            out.signed = true;
            out.signatureFound = signature;
            out.signatureExpected = hmacHex(encoded);
            if (!out.signatureExpected.equalsIgnoreCase(signature)) {
                // Still decode it: the admin has to see what the file claims, to know what changed.
                out.tampered = true;
                out.error = "الملف اتعدّل — التوقيع مش مطابق.";
            }
            try {
                body = new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8);
            } catch (RuntimeException e) {
                out.tampered = true;
                out.error = "الملف اتعدّل — البيانات جواه مش صالحة.";
                return out;
            }
        }

        Person current = null;
        for (String line : body.split("\\R")) {
            String text = line.trim();
            if (text.isEmpty() || text.startsWith("#")) continue;
            int at = text.indexOf('=');
            if (at <= 0) continue;
            String key = normaliseKey(text.substring(0, at));
            String value = text.substring(at + 1).trim();
            // The tool writes «غير متاح» where it could not read a value; that is an empty field,
            // not a value to show in the table or the sheet.
            if (value.equals("غير متاح") || value.equals("-") || value.equals("—")) value = "";
            if (key.isEmpty() || value.isEmpty()) continue;

            if (isNameKey(key)) {
                current = new Person();
                current.index = out.people.size() + 1;
                current.name = value;
                out.people.add(current);
                continue;
            }
            if (isPhoneKey(key)) {
                if (current == null) {
                    current = new Person();
                    current.index = out.people.size() + 1;
                    out.people.add(current);
                }
                current.phone = value;
                continue;
            }
            if (key.startsWith("المحكمه") || key.equals("court")) out.court = value;
            else if (key.startsWith("الكمبيوتر") || key.startsWith("اسم الكمبيوتر") || key.equals("computer")) out.computer = value;
            else if (key.startsWith("ايبي") || key.equals("ip") || key.equals("deviceip")) out.deviceIp = value;
            else if (key.startsWith("بوابه") || key.equals("gateway")) out.gateway = value;
            else if (key.equals("وصفالكارت") || key.equals("adapterdesc")) out.adapterDesc = value;
            else if (key.startsWith("الكارت") || key.equals("adapter")) out.adapter = value;
            else if (key.startsWith("mac") || key.equals("عنوانالكارت")) out.mac = value;
            else if (key.equals("ويندوز") || key.equals("windows")) out.windows = value;
            else if (key.startsWith("وقت") || key.equals("taken") || key.equals("time")) out.taken = value;
            else if (key.startsWith("نسخه") || key.equals("toolversion") || key.equals("version")) out.toolVersion = value;
        }

        // The tool names the file after the entity alone, so the file name is the last resort for
        // the entity when the line that carries it was cut. Older files carried
        // entity__computer__employee__time, so the computer can still come from those.
        String base = ToolStore.safeName(out.fileName).replaceAll("(?i)\\.txt$", "")
                .replaceAll("\\s*\\(\\d+\\)$", "").trim();
        String[] parts = base.split("__");
        if (out.court.isEmpty() && !base.isEmpty()) out.court = parts[0].trim().replace('-', ' ');
        if (out.computer.isEmpty() && parts.length >= 4 && !parts[1].trim().isEmpty()) out.computer = parts[1].trim();

        if (!out.tampered) {
            if (out.court.isEmpty()) out.error = "الملف مش فيه اسم المحكمة أو الجهة.";
            else if (out.people.isEmpty()) out.error = "الملف مش فيه أي موظف.";
            else if (out.taken.isEmpty()) out.error = "الملف مش فيه وقت القراءة، فمش ممكن أعرف هو مكرر ولا لأ.";
        }

        for (Person person : out.people) {
            if (person.name.trim().length() < 2) person.error = "اسم الموظف فاضي أو قصير.";
            else if (!person.phone.matches("\\d{11}")) person.error = "رقم الواتساب مش 11 رقم: " + person.phone;
        }
        return out;
    }

    /** A stable fingerprint of one employee's record, so the same file twice is one registration. */
    String importKey(Person person) {
        String seed = Validation.nameKey(court) + "|" + computer + "|" + taken + "|"
                + person.index + "|" + person.name.trim() + "|" + person.phone;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(seed.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(seed.hashCode());
        }
    }

    private static String firstLine(String text) {
        for (String line : text.split("\\R")) {
            if (!line.trim().isEmpty()) return line.trim();
        }
        return null;
    }

    private static String taggedLine(String text, String tag) {
        for (String line : text.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.startsWith(tag)) return trimmed.substring(tag.length()).trim();
        }
        return null;
    }

    /** The signature this build expects for that exact base64 text. */
    static String hmacHex(String text) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hexBytes(SIGN_KEY_HEX), "HmacSHA256"));
            StringBuilder sb = new StringBuilder();
            for (byte b : mac.doFinal(text.getBytes(StandardCharsets.UTF_8))) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static byte[] hexBytes(String hex) {
        byte[] out = new byte[hex.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    private static boolean isNameKey(String key) {
        return key.startsWith("الموظف") || key.startsWith("اسمالموظف") || key.startsWith("employee")
                || key.startsWith("name");
    }

    private static boolean isPhoneKey(String key) {
        return key.startsWith("الواتساب") || key.startsWith("رقمالواتساب") || key.startsWith("phone")
                || key.startsWith("whatsapp");
    }

    private static String normaliseKey(String key) {
        String text = key.trim().toLowerCase();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '_' || c == ' ' || c == '-' || c == '.') continue;
            if (c == 'أ' || c == 'إ' || c == 'آ') c = 'ا';
            if (c == 'ى') c = 'ي';
            if (c == 'ة') c = 'ه';
            sb.append(c);
        }
        return sb.toString();
    }

    private static String decode(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return "";
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
            return new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
        }
        if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xFE) {
            return new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16LE);
        }
        if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0xFE && (bytes[1] & 0xFF) == 0xFF) {
            return new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16BE);
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
