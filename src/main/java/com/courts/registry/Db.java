package com.courts.registry;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * SQLite store, one connection guarded by a lock.
 *
 * The schema is built and changed only by the migration list: numbered, ordered, add-only, and
 * recorded in schema_version so each start applies just what the file has not seen yet. No table is
 * dropped and no row is rewritten, so the rows already on disk stay exactly as they are and a
 * column that arrives later is simply empty on the old rows. The one thing ever removed is the two
 * MAC columns a previous version created, which no version reads any more.
 *
 * The rules that must hold no matter which page or script posts to the API live here as
 * constraints, not only as page validation: an employee name is unique, a WhatsApp number is
 * unique, and a court / gateway / router MAC may repeat because several PCs share one router.
 */
public final class Db implements AutoCloseable {

    private final Connection conn;
    private final Object lock = new Object();
    private int migrationsApplied;
    private final boolean createdNew;

    public Db(Path file) throws SQLException {
        boolean existed = Files.exists(file);
        conn = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        synchronized (lock) {
            try (Statement st = conn.createStatement()) {
                st.execute("PRAGMA journal_mode=WAL");
                st.execute("PRAGMA synchronous=NORMAL");
                st.execute("PRAGMA busy_timeout=5000");
                st.execute("PRAGMA foreign_keys=ON");
                if (existed && schemaVersionBeforeMigrations() < 7) {
                    // A database written before the offline tool carried two MAC columns filled
                    // from a place that could not read them honestly. They are cleared once, on
                    // the way in to migration 7, which then creates device_mac for the value the
                    // tool on the court PC really reads. From that point the column is data.
                    dropColumnIfPresent(st, "registrations", "router_mac");
                    dropColumnIfPresent(st, "registrations", "device_mac");
                }
            }
            applyMigrations();
        }
        this.createdNew = !existed;
        // Close the file on the way out so SQLite folds its write-ahead log back into the .db.
        // That is what makes "stop the program, then copy court-registration.db" a whole backup.
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            synchronized (lock) {
                try {
                    conn.close();
                } catch (SQLException ignored) {
                    // the process is leaving anyway
                }
            }
        }, "db-close"));
    }

    private static void createSchema(Statement st) throws SQLException {
        st.execute("CREATE TABLE IF NOT EXISTS courts ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "name TEXT NOT NULL,"
                + "name_key TEXT NOT NULL UNIQUE,"
                + "sort_order INTEGER NOT NULL DEFAULT 0,"
                + "closed INTEGER NOT NULL DEFAULT 0,"
                + "hidden INTEGER NOT NULL DEFAULT 0)");
        st.execute("CREATE TABLE IF NOT EXISTS registrations ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "court_id INTEGER NOT NULL,"
                + "court_name TEXT NOT NULL,"
                + "employee_name TEXT NOT NULL,"
                + "name_key TEXT NOT NULL UNIQUE,"
                + "phone TEXT NOT NULL UNIQUE,"
                + "router_gateway TEXT,"
                + "device_ip TEXT,"
                + "created_at TEXT NOT NULL)");
        st.execute("CREATE INDEX IF NOT EXISTS idx_registrations_device_ip ON registrations(device_ip)");
        st.execute("CREATE INDEX IF NOT EXISTS idx_registrations_court ON registrations(court_id)");
    }

    /** The schema version already recorded, read before this run's migrations are applied. */
    private int schemaVersionBeforeMigrations() {
        synchronized (lock) {
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT MAX(version) FROM schema_version")) {
                return rs.next() ? rs.getInt(1) : 0;
            } catch (SQLException e) {
                return 0;
            }
        }
    }

    private static void dropColumnIfPresent(Statement st, String table, String column) {
        try (ResultSet rs = st.executeQuery("PRAGMA table_info(" + table + ")")) {
            boolean present = false;
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("name"))) {
                    present = true;
                    break;
                }
            }
            if (!present) return;
        } catch (SQLException e) {
            return;
        }
        try {
            st.execute("ALTER TABLE " + table + " DROP COLUMN " + column);
            System.out.println("[db] removed the unused column " + table + "." + column);
        } catch (SQLException e) {
            // An old SQLite without DROP COLUMN: the column simply stays and is ignored.
            System.out.println("[db] could not remove " + table + "." + column + " (" + e.getMessage() + ")");
        }
    }

    // -------------------------------------------------------------- migrations

    /**
     * One change to the schema. Migrations only ever ADD: a new column, a new table, a new index.
     * Nothing is dropped and no table is rebuilt, so every existing row is untouched and a column
     * that arrives late is simply empty on the rows written before it.
     */
    @FunctionalInterface
    private interface Step {
        void run(Connection conn) throws SQLException;
    }

    /** One numbered migration. A plain class: this project still compiles at Java 11. */
    private static final class Migration {
        private final int version;
        private final String name;
        private final Step step;

        Migration(int version, String name, Step step) {
            this.version = version;
            this.name = name;
            this.step = step;
        }

        int version() {
            return version;
        }

        String name() {
            return name;
        }

        Step step() {
            return step;
        }
    }

    /**
     * The numbered, ordered list that ships inside the jar. A database records the versions it has
     * seen in schema_version, so each start applies only what is new, in this order, one
     * transaction each. To change the schema later, append a migration here with the next number:
     * nothing already applied is ever re-run, and the rows already on disk stay as they are.
     */
    private static final List<Migration> MIGRATIONS = List.of(
            new Migration(1, "tables and indexes", Db::m001InitialSchema),
            new Migration(2, "courts.closed: a court closes after its first registration", Db::m002CourtClosed),
            new Migration(3, "courts.hidden: hide a court from the registration dropdown", Db::m003CourtHidden),
            new Migration(4, "device_release: the admin can let one machine register again", Db::m004DeviceRelease),
            new Migration(5, "settings: the update-mode switch", Db::m005Settings),
            new Migration(6, "registrations.device_token: the per-browser token that identifies a device",
                    Db::m006DeviceToken),
            new Migration(7, "registrations from the offline tool: mac, adapter, source, import key",
                    Db::m007OfflineTool),
            new Migration(8, "tool files kept for the admin, and the machine facts on the row",
                    Db::m008ToolFiles),
            new Migration(9, "tool_files.signature: signed, unsigned or edited", Db::m009ToolSignature));

    /** The schema this build expects. */
    public static int schemaVersion() {
        return MIGRATIONS.get(MIGRATIONS.size() - 1).version();
    }

    private static void m001InitialSchema(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            createSchema(st);
        }
    }

    private static void m002CourtClosed(Connection conn) throws SQLException {
        if (!addColumnIfMissing(conn, "courts", "closed", "INTEGER NOT NULL DEFAULT 0")) return;
        // The rule arrives with the column: a court that already has a registration is closed.
        try (Statement st = conn.createStatement()) {
            st.executeUpdate("UPDATE courts SET closed = 1"
                    + " WHERE id IN (SELECT DISTINCT court_id FROM registrations)");
        }
    }

    private static void m003CourtHidden(Connection conn) throws SQLException {
        addColumnIfMissing(conn, "courts", "hidden", "INTEGER NOT NULL DEFAULT 0");
    }

    private static void m004DeviceRelease(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS device_release ("
                    + "device_ip TEXT PRIMARY KEY,"
                    + "released_at TEXT NOT NULL)");
        }
    }

    private static void m005Settings(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS settings ("
                    + "key TEXT PRIMARY KEY,"
                    + "value TEXT NOT NULL)");
        }
    }

    /**
     * The device block used to key on the client address alone, which wrongly treats every PC
     * behind one NAT router as the same machine. The token is set by the server in the browser on
     * first contact and sent back with every later request, so two PCs behind one public address
     * are two devices. Rows written before this migration have no token; they keep blocking by
     * address, and the admin release still covers them.
     */
    private static void m006DeviceToken(Connection conn) throws SQLException {
        addColumnIfMissing(conn, "registrations", "device_token", "TEXT");
        try (Statement st = conn.createStatement()) {
            st.execute("CREATE INDEX IF NOT EXISTS idx_registrations_device_token"
                    + " ON registrations(device_token)");
            st.execute("CREATE TABLE IF NOT EXISTS device_release_token ("
                    + "device_token TEXT PRIMARY KEY,"
                    + "released_at TEXT NOT NULL)");
        }
    }

    /**
     * The offline tool runs on the court PC, so its rows carry facts the web page cannot see:
     * the adapter's MAC and name, where the row came from, and a fingerprint of the file so the
     * same file arriving twice is one registration.
     */
    private static void m007OfflineTool(Connection conn) throws SQLException {
        addColumnIfMissing(conn, "registrations", "device_mac", "TEXT");
        addColumnIfMissing(conn, "registrations", "adapter", "TEXT");
        addColumnIfMissing(conn, "registrations", "source", "TEXT NOT NULL DEFAULT 'web'");
        addColumnIfMissing(conn, "registrations", "import_key", "TEXT");
        try (Statement st = conn.createStatement()) {
            st.execute("CREATE INDEX IF NOT EXISTS idx_registrations_import_key ON registrations(import_key)");
        }
    }

    /**
     * The file the employee sent, kept so the admin can see and download it, and the machine facts
     * the offline file carries that the row could not hold before: the computer name and Windows.
     */
    private static void m008ToolFiles(Connection conn) throws SQLException {
        addColumnIfMissing(conn, "registrations", "computer", "TEXT");
        addColumnIfMissing(conn, "registrations", "windows", "TEXT");
        addColumnIfMissing(conn, "registrations", "source_file", "TEXT");
        addColumnIfMissing(conn, "registrations", "imported_at", "TEXT");
        try (Statement st = conn.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS tool_files ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "file_name TEXT NOT NULL,"
                    + "stored_name TEXT NOT NULL,"
                    + "byte_size INTEGER NOT NULL DEFAULT 0,"
                    + "sha256 TEXT,"
                    + "received_at TEXT NOT NULL,"
                    + "added INTEGER NOT NULL DEFAULT 0,"
                    + "rejected INTEGER NOT NULL DEFAULT 0,"
                    + "duplicate INTEGER NOT NULL DEFAULT 0)");
            st.execute("CREATE INDEX IF NOT EXISTS idx_tool_files_received ON tool_files(received_at)");
        }
    }

    /** Whether the file carried a good signature, an old unsigned one, or a broken one. */
    private static void m009ToolSignature(Connection conn) throws SQLException {
        addColumnIfMissing(conn, "tool_files", "signature", "TEXT");
    }

    /**
     * Adds a column unless the table already has it. A database that predates schema_version gets
     * its columns through here without the ALTER failing on one that is already there.
     * Returns true when the column was actually added by this call.
     */
    private static boolean addColumnIfMissing(Connection conn, String table, String column, String definition)
            throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("name"))) return false;
            }
        }
        try (Statement st = conn.createStatement()) {
            st.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
        }
        return true;
    }

    /** Applies every migration this file has not seen yet, in order, each in its own transaction. */
    private void applyMigrations() {
        synchronized (lock) {
            try (Statement st = conn.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS schema_version ("
                        + "version INTEGER PRIMARY KEY,"
                        + "name TEXT NOT NULL,"
                        + "applied_at TEXT NOT NULL)");
            } catch (SQLException e) {
                throw new IllegalStateException("could not create schema_version", e);
            }
            Set<Integer> applied = new TreeSet<>();
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT version FROM schema_version")) {
                while (rs.next()) applied.add(rs.getInt(1));
            } catch (SQLException e) {
                throw new IllegalStateException("could not read schema_version", e);
            }
            int before = applied.size();
            for (Migration m : MIGRATIONS) {
                if (applied.contains(m.version())) continue;
                boolean previous;
                try {
                    previous = conn.getAutoCommit();
                    conn.setAutoCommit(false);
                } catch (SQLException e) {
                    throw new IllegalStateException("could not start migration " + m.version(), e);
                }
                try {
                    m.step().run(conn);
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO schema_version (version, name, applied_at) VALUES (?, ?, ?)")) {
                        ps.setInt(1, m.version());
                        ps.setString(2, m.name());
                        ps.setString(3, java.time.OffsetDateTime.now().toString());
                        ps.executeUpdate();
                    }
                    conn.commit();
                    System.out.println("[db] applied migration " + m.version() + ": " + m.name());
                } catch (SQLException e) {
                    try {
                        conn.rollback();
                    } catch (SQLException ignored) {
                        // the rollback failure is not the story; the migration failure is
                    }
                    throw new IllegalStateException(
                            "migration " + m.version() + " (" + m.name() + ") failed: " + e.getMessage(), e);
                } finally {
                    try {
                        conn.setAutoCommit(previous);
                    } catch (SQLException ignored) {
                        // leave the connection as it is
                    }
                }
            }
            this.migrationsApplied = MIGRATIONS.size() - before;
        }
    }

    /** How many migrations ran on this start. */
    public int migrationsApplied() {
        return migrationsApplied;
    }

    /** True when this run created the database file from nothing. */
    public boolean createdNew() {
        return createdNew;
    }

    // ------------------------------------------------------------------ courts

    /** Courts still open for a first registration: the ones the employee may pick. */
    public List<Map<String, Object>> openCourts() {
        return courtsWhere("WHERE closed = 0 AND hidden = 0");
    }

    /** Every court with its state and how many registrations it holds: the admin view. */
    public List<Map<String, Object>> courtsWithStatus() {
        synchronized (lock) {
            List<Map<String, Object>> out = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT c.id, c.name, c.closed, c.hidden,"
                            + " (SELECT COUNT(*) FROM registrations r WHERE r.court_id = c.id) AS registrations"
                            + " FROM courts c ORDER BY c.sort_order, c.id");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", rs.getLong("id"));
                    row.put("name", rs.getString("name"));
                    row.put("closed", rs.getInt("closed") != 0);
                    row.put("hidden", rs.getInt("hidden") != 0);
                    row.put("registrations", rs.getInt("registrations"));
                    out.add(row);
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not read courts", e);
            }
            return out;
        }
    }

    private List<Map<String, Object>> courtsWhere(String where) {
        synchronized (lock) {
            List<Map<String, Object>> out = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, name FROM courts " + where + " ORDER BY sort_order, id");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", rs.getLong("id"));
                    row.put("name", rs.getString("name"));
                    out.add(row);
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not read courts", e);
            }
            return out;
        }
    }

    public void setCourtClosed(long id, boolean closed) {
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement("UPDATE courts SET closed = ? WHERE id = ?")) {
                ps.setInt(1, closed ? 1 : 0);
                ps.setLong(2, id);
                ps.executeUpdate();
            } catch (SQLException e) {
                throw new IllegalStateException("could not change the court state", e);
            }
        }
    }

    public void setCourtHidden(long id, boolean hidden) {
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement("UPDATE courts SET hidden = ? WHERE id = ?")) {
                ps.setInt(1, hidden ? 1 : 0);
                ps.setLong(2, id);
                ps.executeUpdate();
            } catch (SQLException e) {
                throw new IllegalStateException("could not change the court visibility", e);
            }
        }
    }

    public Map<String, Object> court(long id) {
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, name, closed, hidden FROM courts WHERE id = ?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return null;
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", rs.getLong("id"));
                    row.put("name", rs.getString("name"));
                    row.put("closed", rs.getInt("closed") != 0);
                    row.put("hidden", rs.getInt("hidden") != 0);
                    return row;
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not read court", e);
            }
        }
    }

    public int courtCount() {
        synchronized (lock) {
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM courts")) {
                return rs.next() ? rs.getInt(1) : 0;
            } catch (SQLException e) {
                throw new IllegalStateException("could not count courts", e);
            }
        }
    }

    /** Replaces the whole court list. Registrations keep their court name snapshot, so history survives edits. */
    public void replaceCourts(List<String> names) throws SQLException {
        synchronized (lock) {
            // Which courts are closed travels with the court's name, so re-reading courts.csv on a
            // restart must not reopen everything that was already registered.
            Map<String, Integer> closedByKey = new LinkedHashMap<>();
            Map<String, Integer> hiddenByKey = new LinkedHashMap<>();
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT name_key, closed, hidden FROM courts")) {
                while (rs.next()) {
                    closedByKey.put(rs.getString("name_key"), rs.getInt("closed"));
                    hiddenByKey.put(rs.getString("name_key"), rs.getInt("hidden"));
                }
            }

            boolean previous = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try (Statement st = conn.createStatement()) {
                st.executeUpdate("DELETE FROM courts");
            }
            // Explicit ids keep the list stable across restarts, so a page left open on a court PC
            // keeps pointing at the same court after courts.csv is edited and the app restarts.
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT OR IGNORE INTO courts (id, name, name_key, sort_order, closed, hidden)"
                            + " VALUES (?, ?, ?, ?, ?, ?)")) {
                int order = 0;
                for (String name : names) {
                    String key = Validation.nameKey(name);
                    ps.setInt(1, order + 1);
                    ps.setString(2, name);
                    ps.setString(3, key);
                    ps.setInt(4, order);
                    ps.setInt(5, closedByKey.getOrDefault(key, 0));
                    ps.setInt(6, hiddenByKey.getOrDefault(key, 0));
                    order++;
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            conn.commit();
            conn.setAutoCommit(previous);
        }
    }

    /**
     * A court he adds from the admin page. Its id goes after the highest one in use, so ids stay
     * stable and a page left open on a court PC keeps pointing at the same court.
     * Returns the new id, or null when a court with that name already exists.
     */
    public Long addCourt(String name) {
        synchronized (lock) {
            String key = Validation.nameKey(name);
            try {
                if (courtByNameKey(key) != null) return null;
                long id;
                int order;
                try (Statement st = conn.createStatement();
                     ResultSet rs = st.executeQuery("SELECT COALESCE(MAX(id), 0) AS mx,"
                             + " COALESCE(MAX(sort_order), -1) AS mo FROM courts")) {
                    rs.next();
                    id = rs.getLong("mx") + 1;
                    order = rs.getInt("mo") + 1;
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO courts (id, name, name_key, sort_order, closed, hidden)"
                                + " VALUES (?, ?, ?, ?, 0, 0)")) {
                    ps.setLong(1, id);
                    ps.setString(2, name);
                    ps.setString(3, key);
                    ps.setInt(4, order);
                    ps.executeUpdate();
                }
                return id;
            } catch (SQLException e) {
                throw new IllegalStateException("could not add the court", e);
            }
        }
    }

    /** Renames a court. False when another court already carries that name. */
    public boolean renameCourt(long id, String name) {
        synchronized (lock) {
            String key = Validation.nameKey(name);
            try {
                Map<String, Object> other = courtByNameKey(key);
                if (other != null && ((Number) other.get("id")).longValue() != id) return false;
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE courts SET name = ?, name_key = ? WHERE id = ?")) {
                    ps.setString(1, name);
                    ps.setString(2, key);
                    ps.setLong(3, id);
                    return ps.executeUpdate() > 0;
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not rename the court", e);
            }
        }
    }

    /**
     * Deletes a court. Refused while it still has registrations: those rows are the record he
     * keeps, and a court that disappears would leave them without a home in the filter list.
     */
    public String deleteCourt(long id) {
        synchronized (lock) {
            try (PreparedStatement count = conn.prepareStatement(
                    "SELECT COUNT(*) FROM registrations WHERE court_id = ?")) {
                count.setLong(1, id);
                try (ResultSet rs = count.executeQuery()) {
                    if (rs.next() && rs.getInt(1) > 0) return "has_records";
                }
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM courts WHERE id = ?")) {
                    ps.setLong(1, id);
                    return ps.executeUpdate() > 0 ? "deleted" : "missing";
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not delete the court", e);
            }
        }
    }

    private Map<String, Object> courtByNameKey(String nameKey) {
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, name FROM courts WHERE name_key = ?")) {
                ps.setString(1, nameKey);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return null;
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", rs.getLong("id"));
                    row.put("name", rs.getString("name"));
                    return row;
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not read court", e);
            }
        }
    }

    /**
     * Re-reads the court file: adds the names that are new, keeps the state of the ones already
     * there, and drops the ones that left the file. A court that left the file but still holds
     * registrations is kept, closed and hidden, so its history keeps its home.
     * Returns {added, kept, removed, heldBack}.
     */
    public int[] syncCourts(List<String> names) throws SQLException {
        synchronized (lock) {
            Map<String, Long> idsByKey = new LinkedHashMap<>();
            Map<String, Integer> recordsByKey = new LinkedHashMap<>();
            long nextId = 1;
            int order = 0;
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT c.name_key, c.id, c.sort_order,"
                         + " (SELECT COUNT(*) FROM registrations r WHERE r.court_id = c.id) AS n"
                         + " FROM courts c")) {
                while (rs.next()) {
                    idsByKey.put(rs.getString("name_key"), rs.getLong("id"));
                    recordsByKey.put(rs.getString("name_key"), rs.getInt("n"));
                    nextId = Math.max(nextId, rs.getLong("id") + 1);
                    order = Math.max(order, rs.getInt("sort_order") + 1);
                }
            }
            List<String> wanted = new ArrayList<>();
            for (String name : names) wanted.add(Validation.nameKey(name));

            int added = 0;
            int kept = 0;
            int removed = 0;
            int heldBack = 0;

            boolean previous = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                for (String name : names) {
                    String key = Validation.nameKey(name);
                    if (idsByKey.containsKey(key)) {
                        kept++;
                        continue;
                    }
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO courts (id, name, name_key, sort_order, closed, hidden)"
                                    + " VALUES (?, ?, ?, ?, 0, 0)")) {
                        ps.setLong(1, nextId++);
                        ps.setString(2, name);
                        ps.setString(3, key);
                        ps.setInt(4, order++);
                        ps.executeUpdate();
                    }
                    added++;
                }
                for (Map.Entry<String, Long> e : idsByKey.entrySet()) {
                    if (wanted.contains(e.getKey())) continue;
                    if (recordsByKey.getOrDefault(e.getKey(), 0) > 0) {
                        try (PreparedStatement ps = conn.prepareStatement(
                                "UPDATE courts SET closed = 1, hidden = 1 WHERE id = ?")) {
                            ps.setLong(1, e.getValue());
                            ps.executeUpdate();
                        }
                        heldBack++;
                    } else {
                        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM courts WHERE id = ?")) {
                            ps.setLong(1, e.getValue());
                            ps.executeUpdate();
                        }
                        removed++;
                    }
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(previous);
            }
            return new int[] {added, kept, removed, heldBack};
        }
    }

    /** The numbers at the top of the admin page: courts, employees and today's saves. */
    public Map<String, Object> summary() {
        synchronized (lock) {
            Map<String, Object> out = new LinkedHashMap<>();
            try (Statement st = conn.createStatement()) {
                try (ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM courts")) {
                    rs.next();
                    out.put("courtsTotal", rs.getInt(1));
                }
                try (ResultSet rs = st.executeQuery("SELECT COUNT(DISTINCT court_id) FROM registrations")) {
                    rs.next();
                    out.put("courtsRegistered", rs.getInt(1));
                }
                try (ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM registrations")) {
                    rs.next();
                    out.put("employees", rs.getInt(1));
                }
                try (ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM courts WHERE closed = 0 AND hidden = 0")) {
                    rs.next();
                    out.put("courtsOpen", rs.getInt(1));
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not read the summary", e);
            }
            // created_at carries the court PC's local date, so a plain prefix compare is the
            // same day he sees on the saved card.
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT COUNT(*) FROM registrations WHERE substr(created_at, 1, 10) = ?")) {
                ps.setString(1, java.time.LocalDate.now().toString());
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    out.put("today", rs.getInt(1));
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not count today's saves", e);
            }
            return out;
        }
    }

    // ----------------------------------------------------------- registrations

    public Map<String, Object> registrationByNameKey(String nameKey) {
        return single("SELECT * FROM registrations WHERE name_key = ?", nameKey);
    }

    public Map<String, Object> registrationByPhone(String phone) {
        return single("SELECT * FROM registrations WHERE phone = ?", phone);
    }

    public Map<String, Object> registrationByDeviceIp(String ip) {
        return single("SELECT * FROM registrations WHERE device_ip = ? ORDER BY id DESC LIMIT 1", ip);
    }

    private Map<String, Object> single(String sql, String value) {
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, value);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? map(rs) : null;
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not read registration", e);
            }
        }
    }

    /** Fills the gateway on every record that has none. Returns how many rows changed. */
    public int fillEmptyGateways(String gateway) {
        if (gateway == null || gateway.isEmpty()) return 0;
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE registrations SET router_gateway = ?"
                            + " WHERE router_gateway IS NULL OR TRIM(router_gateway) = ''")) {
                ps.setString(1, gateway);
                return ps.executeUpdate();
            } catch (SQLException e) {
                throw new IllegalStateException("could not fill the empty gateways", e);
            }
        }
    }

    // ---------------------------------------------------------------- settings

    public String setting(String key, String fallback) {
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement("SELECT value FROM settings WHERE key = ?")) {
                ps.setString(1, key);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getString(1) : fallback;
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not read the setting " + key, e);
            }
        }
    }

    public void setSetting(String key, String value) {
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT OR REPLACE INTO settings (key, value) VALUES (?, ?)")) {
                ps.setString(1, key);
                ps.setString(2, value);
                ps.executeUpdate();
            } catch (SQLException e) {
                throw new IllegalStateException("could not write the setting " + key, e);
            }
        }
    }

    /** Update mode: while it is on, a registered machine opens the form again to fix its record. */
    public boolean updateMode() {
        return "1".equals(setting("update_mode", "0"));
    }

    public void setUpdateMode(boolean on) {
        setSetting("update_mode", on ? "1" : "0");
    }

    // ------------------------------------------------------------- device block

    /**
     * A machine that already registered stays blocked: it cannot open the form and it cannot post
     * one. The admin lifts it per record when he needs that machine to register again.
     */
    public boolean deviceReleased(String ip) {
        if (ip == null || ip.isEmpty()) return false;
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT 1 FROM device_release WHERE device_ip = ?")) {
                ps.setString(1, ip);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next();
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not read the device release", e);
            }
        }
    }

    public void releaseDevice(String ip) {
        if (ip == null || ip.isEmpty()) return;
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT OR REPLACE INTO device_release (device_ip, released_at) VALUES (?, ?)")) {
                ps.setString(1, ip);
                ps.setString(2, java.time.OffsetDateTime.now().toString());
                ps.executeUpdate();
            } catch (SQLException e) {
                throw new IllegalStateException("could not release the device", e);
            }
        }
    }

    /** After the machine registers again the block is back, so the release is spent. */
    public void clearRelease(String ip) {
        if (ip == null || ip.isEmpty()) return;
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "DELETE FROM device_release WHERE device_ip = ?")) {
                ps.setString(1, ip);
                ps.executeUpdate();
            } catch (SQLException e) {
                throw new IllegalStateException("could not clear the device release", e);
            }
        }
    }

    public Set<String> releasedIps() {
        synchronized (lock) {
            Set<String> out = new java.util.LinkedHashSet<>();
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT device_ip FROM device_release")) {
                while (rs.next()) out.add(rs.getString(1));
            } catch (SQLException e) {
                throw new IllegalStateException("could not read the device releases", e);
            }
            return out;
        }
    }

    /**
     * The rows that belong to one machine, given every address that machine may look like. The
     * server's own machine is the awkward case: localhost and its LAN address are the same PC, so
     * the block has to treat them as one device.
     */
    public List<Map<String, Object>> registrationsByAnyDeviceIp(List<String> ips) {
        synchronized (lock) {
            List<Map<String, Object>> out = new ArrayList<>();
            if (ips == null || ips.isEmpty()) return out;
            StringBuilder sql = new StringBuilder("SELECT * FROM registrations WHERE device_ip IN (");
            for (int i = 0; i < ips.size(); i++) sql.append(i == 0 ? "?" : ",?");
            sql.append(") ORDER BY id");
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                for (int i = 0; i < ips.size(); i++) ps.setString(i + 1, ips.get(i));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) out.add(map(rs));
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not read the device rows", e);
            }
            return out;
        }
    }

    /** The newest row of one machine, or null. */
    public Map<String, Object> registrationByAnyDeviceIp(List<String> ips) {
        List<Map<String, Object>> rows = registrationsByAnyDeviceIp(ips);
        return rows.isEmpty() ? null : rows.get(rows.size() - 1);
    }

    /**
     * The device token of one record, or empty. Kept out of the row map on purpose: the token is
     * the browser's own identity and has no business in the admin table, the exports or the API.
     */
    public String deviceTokenOf(long id) {
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT device_token FROM registrations WHERE id = ?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return "";
                    String token = rs.getString(1);
                    return token == null ? "" : token.trim();
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not read the device token", e);
            }
        }
    }

    /** The rows written by one browser, found by the token the server set in that browser. */
    public List<Map<String, Object>> registrationsByToken(String token) {
        synchronized (lock) {
            List<Map<String, Object>> out = new ArrayList<>();
            if (token == null || token.isEmpty()) return out;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT * FROM registrations WHERE device_token = ? ORDER BY id")) {
                ps.setString(1, token);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) out.add(map(rs));
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not read the device rows", e);
            }
            return out;
        }
    }

    /** The newest row of one browser, or null. */
    public Map<String, Object> registrationByToken(String token) {
        List<Map<String, Object>> rows = registrationsByToken(token);
        return rows.isEmpty() ? null : rows.get(rows.size() - 1);
    }

    /** True when the admin released this browser, so it may register once more. */
    public boolean tokenReleased(String token) {
        if (token == null || token.isEmpty()) return false;
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT 1 FROM device_release_token WHERE device_token = ?")) {
                ps.setString(1, token);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next();
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not read the device release", e);
            }
        }
    }

    public void releaseToken(String token) {
        if (token == null || token.isEmpty()) return;
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT OR REPLACE INTO device_release_token (device_token, released_at) VALUES (?, ?)")) {
                ps.setString(1, token);
                ps.setString(2, java.time.OffsetDateTime.now().toString());
                ps.executeUpdate();
            } catch (SQLException e) {
                throw new IllegalStateException("could not release the device", e);
            }
        }
    }

    /** After the browser registers again the block is back, so the release is spent. */
    public void clearTokenRelease(String token) {
        if (token == null || token.isEmpty()) return;
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "DELETE FROM device_release_token WHERE device_token = ?")) {
                ps.setString(1, token);
                ps.executeUpdate();
            } catch (SQLException e) {
                throw new IllegalStateException("could not clear the device release", e);
            }
        }
    }

    /** True when any address of this machine was released by the admin. */
    public boolean deviceReleasedAny(List<String> ips) {
        if (ips == null || ips.isEmpty()) return false;
        synchronized (lock) {
            StringBuilder sql = new StringBuilder("SELECT 1 FROM device_release WHERE device_ip IN (");
            for (int i = 0; i < ips.size(); i++) sql.append(i == 0 ? "?" : ",?");
            sql.append(")");
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                for (int i = 0; i < ips.size(); i++) ps.setString(i + 1, ips.get(i));
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next();
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not read the device release", e);
            }
        }
    }

    /** Every row one machine made, oldest first. */
    public List<Map<String, Object>> registrationsByDeviceIp(String ip) {
        synchronized (lock) {
            List<Map<String, Object>> out = new ArrayList<>();
            if (ip == null || ip.isEmpty()) return out;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT * FROM registrations WHERE device_ip = ? ORDER BY id")) {
                ps.setString(1, ip);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) out.add(map(rs));
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not read the device rows", e);
            }
            return out;
        }
    }

    /**
     * Update mode save: the rows this machine already has are updated in place, and a name it does
     * not have yet is added to the same court. One transaction, so a failure leaves nothing behind.
     * Each row is {name, nameKey, phone}.
     */
    public List<Map<String, Object>> applyDeviceUpdate(long courtId, String courtName, String deviceIp,
                                                       String gateway, String createdAt, List<String[]> rows)
            throws SQLException {
        synchronized (lock) {
            boolean previous = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                for (String[] row : rows) {
                    Long id = null;
                    try (PreparedStatement ps = conn.prepareStatement(
                            "SELECT id FROM registrations WHERE name_key = ? AND device_ip = ?")) {
                        ps.setString(1, row[1]);
                        ps.setString(2, deviceIp);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) id = rs.getLong(1);
                        }
                    }
                    if (id != null) {
                        try (PreparedStatement ps = conn.prepareStatement(
                                "UPDATE registrations SET employee_name = ?, phone = ? WHERE id = ?")) {
                            ps.setString(1, row[0]);
                            ps.setString(2, row[2]);
                            ps.setLong(3, id);
                            ps.executeUpdate();
                        }
                    } else {
                        try (PreparedStatement ps = conn.prepareStatement(
                                "INSERT INTO registrations (court_id, court_name, employee_name, name_key, phone,"
                                        + " router_gateway, device_ip, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
                            ps.setLong(1, courtId);
                            ps.setString(2, courtName);
                            ps.setString(3, row[0]);
                            ps.setString(4, row[1]);
                            ps.setString(5, row[2]);
                            ps.setString(6, gateway);
                            ps.setString(7, deviceIp);
                            ps.setString(8, createdAt);
                            ps.executeUpdate();
                        }
                    }
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(previous);
            }
            return registrationsByDeviceIp(deviceIp);
        }
    }

    /** One registration by its id, for the admin actions that work on a row. */
    public Map<String, Object> registrationById(long id) {
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM registrations WHERE id = ?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? map(rs) : null;
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not read the registration", e);
            }
        }
    }

    /** One employee, saved on its own. */
    public Map<String, Object> insert(long courtId, String courtName, String employeeName, String nameKey,
                                      String phone, String gateway, String deviceIp, String createdAt,
                                      String deviceToken)
            throws SQLException {
        synchronized (lock) {
            return insertOne(courtId, courtName, employeeName, nameKey, phone, gateway, deviceIp, createdAt,
                    deviceToken);
        }
    }

    /**
     * Several employees for one court in a single visit: one transaction, so either every row is
     * stored or none is. A unique-constraint violation rolls the whole batch back.
     */
    public List<Map<String, Object>> insertBatch(long courtId, String courtName,
                                                 List<String[]> people, String gateway, String deviceIp,
                                                 String createdAt, String deviceToken) throws SQLException {
        synchronized (lock) {
            boolean previous = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                List<Map<String, Object>> out = new ArrayList<>();
                for (String[] person : people) {
                    out.add(insertOne(courtId, courtName, person[0], person[1], person[2],
                            gateway, deviceIp, createdAt, deviceToken));
                }
                conn.commit();
                return out;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(previous);
            }
        }
    }

    private Map<String, Object> insertOne(long courtId, String courtName, String employeeName, String nameKey,
                                          String phone, String gateway, String deviceIp, String createdAt,
                                          String deviceToken)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO registrations (court_id, court_name, employee_name, name_key, phone,"
                        + " router_gateway, device_ip, created_at, device_token)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, courtId);
            ps.setString(2, courtName);
            ps.setString(3, employeeName);
            ps.setString(4, nameKey);
            ps.setString(5, phone);
            ps.setString(6, gateway);
            ps.setString(7, deviceIp);
            ps.setString(8, createdAt);
            ps.setString(9, deviceToken);
            ps.executeUpdate();
            // A court stays open after a registration on purpose: one court can have two or three
            // PCs behind one router, and every one of them registers its own employees. The guard
            // against the same machine registering twice is the per-browser token, not the court.
            // The admin closes a court by hand when that court is finished.
            long id;
            try (ResultSet keys = ps.getGeneratedKeys()) {
                id = keys.next() ? keys.getLong(1) : -1L;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", id);
            row.put("court", courtName);
            row.put("employee_name", employeeName);
            row.put("phone", phone);
            row.put("router_gateway", gateway);
            row.put("device_ip", deviceIp);
            row.put("created_at", createdAt);
            return row;
        }
    }

    /**
     * One row that came back from the offline tool. No device block is applied here: the tool has
     * already run on that machine, and the file is the record of it.
     */
    public Map<String, Object> insertImported(long courtId, String courtName, String employeeName,
                                              String nameKey, String phone, String gateway, String deviceIp,
                                              String mac, String adapter, String computer, String windows,
                                              String sourceFile, String createdAt, String importedAt,
                                              String importKey)
            throws SQLException {
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO registrations (court_id, court_name, employee_name, name_key, phone,"
                            + " router_gateway, device_ip, created_at, device_mac, adapter, computer, windows,"
                            + " source_file, imported_at, source, import_key)"
                            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'offline', ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, courtId);
                ps.setString(2, courtName);
                ps.setString(3, employeeName);
                ps.setString(4, nameKey);
                ps.setString(5, phone);
                ps.setString(6, gateway);
                ps.setString(7, deviceIp);
                ps.setString(8, createdAt);
                ps.setString(9, mac);
                ps.setString(10, adapter);
                ps.setString(11, computer);
                ps.setString(12, windows);
                ps.setString(13, sourceFile);
                ps.setString(14, importedAt);
                ps.setString(15, importKey);
                ps.executeUpdate();
                long id;
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    id = keys.next() ? keys.getLong(1) : -1L;
                }
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", id);
                row.put("court", courtName);
                row.put("employee_name", employeeName);
                row.put("phone", phone);
                row.put("router_gateway", gateway);
                row.put("device_ip", deviceIp);
                row.put("device_mac", mac);
                row.put("adapter", adapter);
                row.put("computer", computer);
                row.put("windows", windows);
                row.put("source_file", sourceFile);
                row.put("created_at", createdAt);
                row.put("imported_at", importedAt);
                return row;
            } catch (SQLException e) {
                throw e;
            }
        }
    }

    /**
     * The court or entity named in an imported file, created when it is not in the list yet.
     * The system serves more than the courts in courts.csv, so a file from an entity he has not
     * entered must still land as a registration instead of being thrown away.
     */
    public long ensureCourt(String name) {
        String key = Validation.nameKey(name);
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM courts WHERE name_key = ?")) {
                ps.setString(1, key);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return rs.getLong(1);
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not read the court", e);
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO courts (name, name_key, sort_order, closed, hidden)"
                            + " VALUES (?, ?, (SELECT COALESCE(MAX(sort_order), 0) + 1 FROM courts), 0, 0)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, name.trim());
                ps.setString(2, key);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    return keys.next() ? keys.getLong(1) : -1L;
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not add the court", e);
            }
        }
    }

    /** True when a file with this fingerprint is already stored. */
    public boolean importKeyExists(String importKey) {
        if (importKey == null || importKey.isEmpty()) return false;
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT 1 FROM registrations WHERE import_key = ?")) {
                ps.setString(1, importKey);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next();
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not read the import key", e);
            }
        }
    }

    /** One uploaded file from a court, with what it added. */
    public long insertToolFile(String fileName, String storedName, int byteSize, String sha256,
                               String receivedAt, int added, int rejected, int duplicate, String signature)
            throws SQLException {
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO tool_files (file_name, stored_name, byte_size, sha256, received_at,"
                            + " added, rejected, duplicate, signature) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, fileName);
                ps.setString(2, storedName);
                ps.setInt(3, byteSize);
                ps.setString(4, sha256);
                ps.setString(5, receivedAt);
                ps.setInt(6, added);
                ps.setInt(7, rejected);
                ps.setInt(8, duplicate);
                ps.setString(9, signature);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    return keys.next() ? keys.getLong(1) : -1L;
                }
            }
        }
    }

    /** Every file the courts sent, newest first. */
    public List<Map<String, Object>> toolFiles() {
        synchronized (lock) {
            List<Map<String, Object>> out = new ArrayList<>();
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT * FROM tool_files ORDER BY id DESC")) {
                while (rs.next()) out.add(toolFileRow(rs));
            } catch (SQLException e) {
                throw new IllegalStateException("could not read the tool files", e);
            }
            return out;
        }
    }

    public Map<String, Object> toolFile(long id) {
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM tool_files WHERE id = ?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? toolFileRow(rs) : null;
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not read the tool file", e);
            }
        }
    }

    private static Map<String, Object> toolFileRow(ResultSet rs) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", rs.getLong("id"));
        row.put("file_name", rs.getString("file_name"));
        row.put("stored_name", rs.getString("stored_name"));
        row.put("byte_size", rs.getLong("byte_size"));
        row.put("sha256", rs.getString("sha256"));
        row.put("received_at", rs.getString("received_at"));
        row.put("added", rs.getInt("added"));
        row.put("rejected", rs.getInt("rejected"));
        row.put("duplicate", rs.getInt("duplicate"));
        row.put("signature", rs.getString("signature"));
        return row;
    }

    /** Everything that came from the offline tool, oldest first. */
    public List<Map<String, Object>> importedRows() {
        synchronized (lock) {
            List<Map<String, Object>> out = new ArrayList<>();
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery(
                         "SELECT * FROM registrations WHERE source = 'offline' ORDER BY id")) {
                while (rs.next()) out.add(map(rs));
            } catch (SQLException e) {
                throw new IllegalStateException("could not read the imported rows", e);
            }
            return out;
        }
    }

    public List<Map<String, Object>> all() {
        synchronized (lock) {
            List<Map<String, Object>> out = new ArrayList<>();
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT * FROM registrations ORDER BY id")) {
                while (rs.next()) out.add(map(rs));
            } catch (SQLException e) {
                throw new IllegalStateException("could not read registrations", e);
            }
            return out;
        }
    }

    public int total() {
        synchronized (lock) {
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM registrations")) {
                return rs.next() ? rs.getInt(1) : 0;
            } catch (SQLException e) {
                throw new IllegalStateException("could not count registrations", e);
            }
        }
    }

    public Map<String, Object> byId(long id) {
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM registrations WHERE id = ?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? map(rs) : null;
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not read the registration", e);
            }
        }
    }

    /**
     * Filtered page of registrations. The name is matched on the normalised key, so a search for
     * «احمد» also finds «أحمد»; the phone is matched as a digit fragment.
     */
    public List<Map<String, Object>> search(String nameKey, String phone, Long courtId, int limit, int offset) {
        StringBuilder sql = new StringBuilder("SELECT * FROM registrations");
        List<Object> params = new ArrayList<>();
        where(sql, params, nameKey, phone, courtId);
        sql.append(" ORDER BY id DESC LIMIT ? OFFSET ?");
        params.add(limit);
        params.add(offset);
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                bind(ps, params);
                List<Map<String, Object>> out = new ArrayList<>();
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) out.add(map(rs));
                }
                return out;
            } catch (SQLException e) {
                throw new IllegalStateException("could not search registrations", e);
            }
        }
    }

    public int count(String nameKey, String phone, Long courtId) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM registrations");
        List<Object> params = new ArrayList<>();
        where(sql, params, nameKey, phone, courtId);
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                bind(ps, params);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getInt(1) : 0;
                }
            } catch (SQLException e) {
                throw new IllegalStateException("could not count registrations", e);
            }
        }
    }

    private static void where(StringBuilder sql, List<Object> params, String nameKey, String phone, Long courtId) {
        List<String> parts = new ArrayList<>();
        if (nameKey != null && !nameKey.isBlank()) {
            parts.add("name_key LIKE ?");
            params.add("%" + nameKey.trim() + "%");
        }
        if (phone != null && !phone.isBlank()) {
            parts.add("phone LIKE ?");
            params.add("%" + phone.trim() + "%");
        }
        if (courtId != null) {
            parts.add("court_id = ?");
            params.add(courtId);
        }
        if (!parts.isEmpty()) {
            sql.append(" WHERE ").append(String.join(" AND ", parts));
        }
    }

    private static void bind(PreparedStatement ps, List<Object> params) throws SQLException {
        for (int i = 0; i < params.size(); i++) {
            Object value = params.get(i);
            if (value instanceof Integer) {
                ps.setInt(i + 1, (Integer) value);
            } else if (value instanceof Long) {
                ps.setLong(i + 1, (Long) value);
            } else {
                ps.setString(i + 1, String.valueOf(value));
            }
        }
    }

    /** Updates the three fields a person types. Throws when the name or the phone is already taken. */
    public boolean update(long id, long courtId, String courtName, String employeeName, String nameKey, String phone)
            throws SQLException {
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE registrations SET court_id = ?, court_name = ?, employee_name = ?,"
                            + " name_key = ?, phone = ? WHERE id = ?")) {
                ps.setLong(1, courtId);
                ps.setString(2, courtName);
                ps.setString(3, employeeName);
                ps.setString(4, nameKey);
                ps.setString(5, phone);
                ps.setLong(6, id);
                return ps.executeUpdate() > 0;
            }
        }
    }

    public boolean delete(long id) {
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement("DELETE FROM registrations WHERE id = ?")) {
                ps.setLong(1, id);
                return ps.executeUpdate() > 0;
            } catch (SQLException e) {
                throw new IllegalStateException("could not delete the registration", e);
            }
        }
    }

    private static Map<String, Object> map(ResultSet rs) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", rs.getLong("id"));
        row.put("court_id", rs.getLong("court_id"));
        row.put("court_name", rs.getString("court_name"));
        row.put("employee_name", rs.getString("employee_name"));
        row.put("phone", rs.getString("phone"));
        row.put("router_gateway", rs.getString("router_gateway"));
        row.put("device_ip", rs.getString("device_ip"));
        row.put("device_token", rs.getString("device_token"));
        row.put("device_mac", rs.getString("device_mac"));
        row.put("adapter", rs.getString("adapter"));
        row.put("computer", rs.getString("computer"));
        row.put("windows", rs.getString("windows"));
        row.put("source_file", rs.getString("source_file"));
        row.put("imported_at", rs.getString("imported_at"));
        row.put("source", rs.getString("source"));
        row.put("created_at", rs.getString("created_at"));
        return row;
    }

    @Override
    public void close() {
        synchronized (lock) {
            try {
                conn.close();
            } catch (SQLException ignored) {
                // shutting down anyway
            }
        }
    }
}
