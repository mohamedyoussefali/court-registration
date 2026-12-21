package com.courts.registry;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The court list comes from a CSV file he can edit.
 *
 * Looked for, in order: -Dcourts.csv / COURTS_CSV, ./courts.csv, <data dir>/courts.csv, then the
 * copy beside the jar. If none exists, the copy bundled in the jar is written to ./courts.csv so
 * there is always an obvious file to open and edit. Lines starting with # are comments.
 *
 * When an external file is in use the list is re-read on every start, so editing the file and
 * restarting is all it takes. Registrations keep their own copy of the court name, so renaming or
 * removing a court never rewrites history.
 */
public final class CourtSeed {

    private final Path file;
    private final boolean external;
    private final List<String> names;

    private CourtSeed(Path file, boolean external, List<String> names) {
        this.file = file;
        this.external = external;
        this.names = names;
    }

    public Path file() {
        return file;
    }

    public int size() {
        return names.size();
    }

    public static CourtSeed load(Path dataDir) throws IOException {
        String property = System.getProperty("courts.csv");
        if (property == null || property.trim().isEmpty()) {
            property = System.getenv("COURTS_CSV");
        }

        List<Path> candidates = new ArrayList<>();
        if (property != null && !property.trim().isEmpty()) {
            candidates.add(Paths.get(property.trim()).toAbsolutePath().normalize());
        }
        Path workingDir = Paths.get("courts.csv").toAbsolutePath().normalize();
        candidates.add(workingDir);
        Path dataDirFile = dataDir.resolve("courts.csv").toAbsolutePath().normalize();
        if (!dataDirFile.equals(workingDir)) candidates.add(dataDirFile);
        candidates.add(jarDirectory().resolve("courts.csv"));

        for (Path candidate : candidates) {
            if (Files.isRegularFile(candidate)) {
                List<String> parsed = parse(candidate);
                if (!parsed.isEmpty()) {
                    return new CourtSeed(candidate, true, parsed);
                }
            }
        }

        // Nothing on disk yet: drop the bundled list next to the jar so it can be edited.
        Path target = Files.isWritable(jarDirectory()) ? jarDirectory().resolve("courts.csv") : workingDir;
        try (InputStream in = CourtSeed.class.getResourceAsStream("/courts.csv")) {
            if (in != null) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
                List<String> parsed = parse(target);
                if (!parsed.isEmpty()) {
                    return new CourtSeed(target, true, parsed);
                }
            }
        } catch (IOException e) {
            System.err.println("could not write " + target + ": " + e.getMessage());
        }
        List<String> bundled = parseResource();
        return new CourtSeed(target, false, bundled);
    }

    public int apply(Db db) throws SQLException {
        if (external || db.courtCount() == 0) {
            db.replaceCourts(names);
        }
        return db.courtCount();
    }

    private static List<String> parseResource() {
        try (InputStream in = CourtSeed.class.getResourceAsStream("/courts.csv")) {
            if (in == null) return new ArrayList<>();
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return parseLines(text);
        } catch (IOException e) {
            return new ArrayList<>();
        }
    }

    private static List<String> parse(Path file) {
        try {
            return parseLines(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
        } catch (IOException e) {
            System.err.println("could not read " + file + ": " + e.getMessage());
            return new ArrayList<>();
        }
    }

    private static List<String> parseLines(String text) {
        List<String> names = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        for (String raw : text.split("\\R")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            // tolerate a one-column CSV header
            if (line.equalsIgnoreCase("court") || line.equals("المحكمة")) continue;
            if (line.startsWith("\"") && line.endsWith("\"") && line.length() > 1) {
                line = line.substring(1, line.length() - 1).replace("\"\"", "\"").trim();
            }
            if (line.isEmpty()) continue;
            if (!seen.add(Validation.nameKey(line))) continue;
            names.add(line);
        }
        return names;
    }

    private static Path jarDirectory() {
        try {
            Path location = Paths.get(CourtSeed.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return Files.isDirectory(location) ? location : location.getParent();
        } catch (Exception e) {
            return Paths.get(".").toAbsolutePath().normalize();
        }
    }
}
