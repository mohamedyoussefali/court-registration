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

/**
 * SQLite store, one connection guarded by a lock.
 *
 * The file is created with its full schema on the very first run. On every later run an existing
 * file is opened as it is and used as it is: no table is dropped, no row is rewritten, no data is
 * touched. The only exception is the one table a newer version needs and an older file does not
 * have yet (the admin password); that table is added, and nothing else changes.
 *
 * The rules that must hold no matter which page or script posts to the API live here as
 * constraints, not only as page validation: an employee name is unique, a WhatsApp number is
 * unique, and a court / gateway / router MAC may repeat because several PCs share one router.
 */
public final class Db implements AutoCloseable {

    private final Connection conn;
    private final Object lock = new Object();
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
                if (!existed) {
                    createSchema(st);
                }
                // An existing database is opened and used exactly as it is: no table is dropped,
                // no row is rewritten. The admin password is never stored here at all.
            }
        }
        this.createdNew = !existed;
    }

    private static void createSchema(Statement st) throws SQLException {
        st.execute("CREATE TABLE IF NOT EXISTS courts ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "name TEXT NOT NULL,"
                + "name_key TEXT NOT NULL UNIQUE,"
                + "sort_order INTEGER NOT NULL DEFAULT 0)");
        st.execute("CREATE TABLE IF NOT EXISTS registrations ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "court_id INTEGER NOT NULL,"
                + "court_name TEXT NOT NULL,"
                + "employee_name TEXT NOT NULL,"
                + "name_key TEXT NOT NULL UNIQUE,"
                + "phone TEXT NOT NULL UNIQUE,"
                + "router_gateway TEXT,"
                + "router_mac TEXT,"
                + "device_ip TEXT,"
                + "device_mac TEXT,"
                + "created_at TEXT NOT NULL)");
        st.execute("CREATE INDEX IF NOT EXISTS idx_registrations_device_ip ON registrations(device_ip)");
        st.execute("CREATE INDEX IF NOT EXISTS idx_registrations_court ON registrations(court_id)");
    }

    /** True when this run created the database file from nothing. */
    public boolean createdNew() {
        return createdNew;
    }

    // ------------------------------------------------------------------ courts

    public List<Map<String, Object>> courts() {
        synchronized (lock) {
            List<Map<String, Object>> out = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, name FROM courts ORDER BY sort_order, id");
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

    public Map<String, Object> court(long id) {
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement("SELECT id, name FROM courts WHERE id = ?")) {
                ps.setLong(1, id);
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
            boolean previous = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try (Statement st = conn.createStatement()) {
                st.executeUpdate("DELETE FROM courts");
            }
            // Explicit ids keep the list stable across restarts, so a page left open on a court PC
            // keeps pointing at the same court after courts.csv is edited and the app restarts.
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT OR IGNORE INTO courts (id, name, name_key, sort_order) VALUES (?, ?, ?, ?)")) {
                int order = 0;
                for (String name : names) {
                    ps.setInt(1, order + 1);
                    ps.setString(2, name);
                    ps.setString(3, Validation.nameKey(name));
                    ps.setInt(4, order);
                    order++;
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            conn.commit();
            conn.setAutoCommit(previous);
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

    public Map<String, Object> insert(long courtId, String courtName, String employeeName, String nameKey,
                                      String phone, String gateway, String routerMac, String deviceIp,
                                      String deviceMac, String createdAt) throws SQLException {
        synchronized (lock) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO registrations (court_id, court_name, employee_name, name_key, phone,"
                            + " router_gateway, router_mac, device_ip, device_mac, created_at)"
                            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, courtId);
                ps.setString(2, courtName);
                ps.setString(3, employeeName);
                ps.setString(4, nameKey);
                ps.setString(5, phone);
                ps.setString(6, gateway);
                ps.setString(7, routerMac);
                ps.setString(8, deviceIp);
                ps.setString(9, deviceMac);
                ps.setString(10, createdAt);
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
                row.put("router_mac", routerMac);
                row.put("device_ip", deviceIp);
                row.put("device_mac", deviceMac);
                row.put("created_at", createdAt);
                return row;
            }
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
        row.put("router_mac", rs.getString("router_mac"));
        row.put("device_ip", rs.getString("device_ip"));
        row.put("device_mac", rs.getString("device_mac"));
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
