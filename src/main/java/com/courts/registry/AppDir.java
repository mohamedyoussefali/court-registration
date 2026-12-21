package com.courts.registry;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** Where the app keeps its files: beside the jar, unless that is not writable. */
final class AppDir {

    private AppDir() {
    }

    /** The folder holding the jar (or the classes folder when run from a build). */
    static Path jarDirectory() {
        try {
            Path location = Paths.get(AppDir.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return Files.isDirectory(location) ? location : location.getParent();
        } catch (Exception e) {
            return Paths.get(".").toAbsolutePath().normalize();
        }
    }

    /**
     * The data folder: --data / DATA_DIR when given, otherwise the jar's own folder so the database
     * and courts.csv always sit next to the jar he double-clicked, whatever the working directory is.
     */
    static Path dataDirectory(String[] args) {
        String explicit = strArg(args, "--data");
        if (explicit == null) explicit = System.getenv("DATA_DIR");
        if (explicit != null && !explicit.trim().isEmpty()) {
            return Paths.get(explicit.trim()).toAbsolutePath().normalize();
        }
        Path jarDir = jarDirectory();
        if (Files.isWritable(jarDir)) return jarDir;
        Path working = Paths.get(".").toAbsolutePath().normalize();
        System.err.println("note: " + jarDir + " is not writable, using " + working + " for the database");
        return working;
    }

    static String strArg(String[] args, String name) {
        for (int i = 0; i < args.length - 1; i++) {
            if (args[i].equals(name)) return args[i + 1];
        }
        for (String arg : args) {
            if (arg.startsWith(name + "=")) return arg.substring(name.length() + 1);
        }
        return null;
    }
}
