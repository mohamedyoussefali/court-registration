package com.courts.registry;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;

/**
 * The original files that came back from the court PCs.
 *
 * The admin needs the file itself, not only the rows read out of it: he may want to look at what
 * the employee actually sent, or download the batch and keep it. Each upload is written once, under
 * a stamped name that cannot clash with another file and cannot point outside this folder.
 */
final class ToolStore {

    private final Path dir;

    ToolStore(Path dataDir) {
        this.dir = dataDir.resolve("tool-files");
    }

    Path dir() {
        return dir;
    }

    /**
     * Writes the uploaded bytes and returns the name they were stored under.
     *
     * The name on disk is plain ASCII on purpose: the file the court sends is named in Arabic, and
     * the server's own charset may not be able to turn that into a path at all (a Linux box with a
     * C locale refuses it). The name the employee gave the file is kept in the database and is the
     * name the admin sees and downloads it under.
     */
    String save(String fileName, byte[] bytes) throws IOException {
        Files.createDirectories(dir);
        String stamp = OffsetDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        String stored = stamp + "-" + System.nanoTime() % 100000 + ".txt";
        int n = 2;
        while (Files.exists(dir.resolve(stored))) {
            stored = stamp + "-" + (System.nanoTime() % 100000) + "-" + n++ + ".txt";
        }
        Files.write(dir.resolve(stored), bytes);
        return stored;
    }

    /** The bytes of one stored file. Refuses a name that would step outside the folder. */
    byte[] read(String storedName) throws IOException {
        Path file = dir.resolve(String.valueOf(storedName)).normalize();
        if (!file.startsWith(dir)) throw new IOException("outside the tool-files folder");
        return Files.readAllBytes(file);
    }

    static String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            StringBuilder sb = new StringBuilder();
            for (byte b : digest.digest(bytes)) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * The file's own name, with any folder part removed (a folder picker sends
     * {@code sub/file.txt}) and characters Windows refuses in a name replaced.
     */
    static String safeName(String name) {
        String base = name == null ? "" : name.trim();
        int cut = Math.max(base.lastIndexOf('/'), base.lastIndexOf('\\'));
        if (cut >= 0) base = base.substring(cut + 1);
        base = base.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        if (base.isEmpty()) return "file.txt";
        if (base.length() > 140) base = base.substring(base.length() - 140);
        return base;
    }
}
