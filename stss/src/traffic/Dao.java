package traffic;

import java.sql.*;
import java.util.*;

/** JDBC data access (H2 embedded database). Table RUNS stores saved simulation results. */
public class Dao {
    private final String url;
    public Dao(String dir) throws SQLException {
        url = "jdbc:h2:file:" + dir + "/traffic";
        try (Connection c = DriverManager.getConnection(url); Statement st = c.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS runs(id INT AUTO_INCREMENT PRIMARY KEY, created TIMESTAMP DEFAULT CURRENT_TIMESTAMP, "
                    + "scenario VARCHAR(40), controller VARCHAR(20), sim_seconds INT, arrived INT, processed INT, avg_wait DOUBLE, switches INT)");
            // upgrade older databases: which detection source drove the signals in this run
            st.execute("ALTER TABLE runs ADD COLUMN IF NOT EXISTS detection_mode VARCHAR(12) DEFAULT 'off'");
            st.execute("CREATE TABLE IF NOT EXISTS detection_log(id INT AUTO_INCREMENT PRIMARY KEY, created TIMESTAMP DEFAULT CURRENT_TIMESTAMP, "
                    + "source VARCHAR(10), direction VARCHAR(5), vehicles INT, cars INT, bikes INT, buses INT, trucks INT, confidence DOUBLE, note VARCHAR(120))");
        }
    }
    /** Camera captures are stored here (no images, only counts). */
    public void logDetection(String source, String dir, int vehicles, int cars, int bikes, int buses, int trucks, double conf, String note) throws SQLException {
        try (Connection c = DriverManager.getConnection(url);
             PreparedStatement ps = c.prepareStatement("INSERT INTO detection_log(source,direction,vehicles,cars,bikes,buses,trucks,confidence,note) VALUES(?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, source); ps.setString(2, dir); ps.setInt(3, vehicles); ps.setInt(4, cars); ps.setInt(5, bikes); ps.setInt(6, buses); ps.setInt(7, trucks);
            ps.setDouble(8, conf); ps.setString(9, note); ps.executeUpdate();
        }
    }
    public void insert(String scenario, String controller, int secs, int arrived, int processed, double avgWait, int switches) throws SQLException { insert(scenario, controller, secs, arrived, processed, avgWait, switches, "off"); }
    public void insert(String scenario, String controller, int secs, int arrived, int processed, double avgWait, int switches, String mode) throws SQLException {
        try (Connection c = DriverManager.getConnection(url);
             PreparedStatement ps = c.prepareStatement("INSERT INTO runs(scenario,controller,sim_seconds,arrived,processed,avg_wait,switches,detection_mode) VALUES(?,?,?,?,?,?,?,?)")) {
            ps.setString(1, scenario); ps.setString(2, controller); ps.setInt(3, secs); ps.setInt(4, arrived);
            ps.setInt(5, processed); ps.setDouble(6, avgWait); ps.setInt(7, switches); ps.setString(8, mode); ps.executeUpdate();
        }
    }
    public List<Map<String, Object>> list() throws SQLException {
        List<Map<String, Object>> rows = new ArrayList<>();
        try (Connection c = DriverManager.getConnection(url); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM runs ORDER BY id DESC LIMIT 50")) {
            while (rs.next()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", rs.getInt("id")); m.put("created", rs.getTimestamp("created").toString().substring(0, 19));
                m.put("scenario", rs.getString("scenario")); m.put("controller", rs.getString("controller"));
                m.put("secs", rs.getInt("sim_seconds")); m.put("arrived", rs.getInt("arrived")); m.put("processed", rs.getInt("processed"));
                m.put("avgWait", rs.getDouble("avg_wait")); m.put("switches", rs.getInt("switches")); m.put("mode", rs.getString("detection_mode")); rows.add(m);
            }
        }
        return rows;
    }
    public int count() throws SQLException {
        try (Connection c = DriverManager.getConnection(url); Statement st = c.createStatement(); ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM runs")) { rs.next(); return rs.getInt(1); }
    }
}
