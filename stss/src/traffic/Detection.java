package traffic;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/**
 * DETECTION LAYER (separate from signal control).
 * Collects traffic observations from two kinds of sensors and turns them into ONE estimate per road:
 *   - CAMERA : vehicle counts sent by the browser after TensorFlow.js has looked at a captured picture.
 *   - GPS    : anonymous probe-device reports (speed + position). Position is used only to decide which
 *              approach road a device is on and is then thrown away; only speed/approach/time are kept.
 * The signal Controller never sees cameras or GPS. It only receives a perceived queue size per road
 * (see Simulation.step -> perceive). Missing data is never treated as "zero traffic": a road with no valid
 * detection falls back to the junction's own sensors and is labelled that way.
 */
public class Detection {
    public static final String[] D = {"N", "E", "S", "W"};
    public static final String[] NAMES = {"North", "East", "South", "West"};
    static final double[] BEARING = {0, 90, 180, 270};            // direction FROM the junction centre TO each approach road
    static final double[] SIM_RATE = {1.5, 4, 9};                 // vehicles/minute used to drive the animation in GPS simulation
    static final int[] SIM_VEHICLES = {3, 8, 16};                 // vehicles on an approach for level LOW / MODERATE / HEAVY
    static final double[][] SIM_SPEED = {{7, 13}, {2.5, 7}, {0, 2}}; // m/s ranges per level

    // ---- configuration (changed from the UI) ----
    public volatile String mode = "off";            // off | camera | gps | hybrid
    public volatile String gpsSource = "sim";       // sim | real
    public volatile double wCam = 0.6, wGps = 0.4;  // hybrid weights (always sum to 1)
    public volatile double participation = 0.25;    // share of vehicles that carry a reporting device
    public volatile double radius = 200;            // metres: devices farther than this from the junction are ignored
    public volatile double centerLat = 0, centerLng = 0; public volatile boolean centerSet = false;
    public volatile long gpsTtlMs = 15000, camTtlMs = 120000;
    public final int[] simLevel = {1, 1, 1, 1};     // GPS simulation level per road: 0 LOW, 1 MODERATE, 2 HEAVY
    private final String salt = Long.toHexString(new Random().nextLong());
    private final Random rnd = new Random();

    // ---- camera data ----
    public static class Cam { public int car, bike, bus, truck; public double conf; public long atMs; public double simT; public int processedAt; public String layout = "";
        public int total() { return car + bike + bus + truck; } }
    public final Cam[] cam = new Cam[4];

    // ---- GPS data ----
    static class Probe { double speed; long ms; boolean manual; }
    private final Map<String, Probe>[] real = newStores(), sim = newStores();
    @SuppressWarnings("unchecked") private static Map<String, Probe>[] newStores() { Map<String, Probe>[] m = new Map[4]; for (int i = 0; i < 4; i++) m[i] = new HashMap<>(); return m; }
    public long realAccepted = 0, realRejected = 0;

    public static class Agg { public int devices, stopped, slow; public double avgKmh, estVehicles, queueEq, density; public String level = "NONE"; public boolean valid, manual; }
    public static class Est { public int road; public Double cam, gps; public double fused; public int used; public String src; public boolean fallback; public double density; public String level; }

    private Agg[] aggs = new Agg[4]; private long aggAt = 0, lastTick = 0;
    private final String[] lastSrc = new String[4];
    private final LinkedList<String> events = new LinkedList<>();

    public synchronized void event(String m) {
        events.addFirst(new java.text.SimpleDateFormat("HH:mm:ss").format(new Date()) + "  " + m);
        while (events.size() > 25) events.removeLast();
    }
    public synchronized List<String> events() { return new ArrayList<>(events); }

    public boolean usesCamera() { return mode.equals("camera") || mode.equals("hybrid"); }
    public boolean usesGps() { return mode.equals("gps") || mode.equals("hybrid"); }
    public boolean active() { return !mode.equals("off"); }

    public synchronized void setMode(String m) {
        if (!Arrays.asList("off", "camera", "gps", "hybrid").contains(m)) throw new IllegalArgumentException("Unknown mode");
        if (!m.equals(mode)) event(m.equals("off") ? "Detection STOPPED - controller uses the junction's own sensors" : "Detection STARTED in " + m.toUpperCase() + " mode");
        mode = m; Arrays.fill(lastSrc, null); aggAt = 0; lastTick = 0;
        if (m.equals("off")) { for (Map<String, Probe> s : sim) s.clear(); }
    }

    public synchronized void setWeights(double camPct, double gpsPct) {
        if (!(camPct >= 0 && gpsPct >= 0) || camPct + gpsPct <= 0) throw new IllegalArgumentException("Weights must be positive");
        double s = camPct + gpsPct; wCam = camPct / s; wGps = gpsPct / s;
    }

    // ===================================================== CAMERA
    public synchronized void setCamera(int road, int car, int bike, int bus, int truck, double conf, Simulation s, String layout) {
        Cam c = new Cam(); c.car = car; c.bike = bike; c.bus = bus; c.truck = truck; c.conf = conf; c.atMs = System.currentTimeMillis();
        c.simT = s.t; c.processedAt = s.processed[road]; c.layout = layout; cam[road] = c; aggAt = 0;
        event("Camera: " + NAMES[road] + " = " + c.total() + " vehicle(s)");
    }
    public synchronized void clearCamera() { Arrays.fill(cam, null); event("Camera data cleared"); }

    /** Camera counts are a snapshot. Vehicles that have crossed the stop line since the capture are subtracted. */
    private Double camEst(int i, Simulation s) {
        Cam c = cam[i];
        if (c == null || System.currentTimeMillis() - c.atMs > camTtlMs || s.t < c.simT) return null;
        return (double) Math.max(0, c.total() - Math.max(0, s.processed[i] - c.processedAt));
    }

    // ===================================================== GPS
    /** Which approach is a point on? bearing from junction centre decides; returns -1 if outside the radius or inside the junction box. */
    static int associate(double lat, double lng, double cLat, double cLng, double radius) {
        double dN = (lat - cLat) * 111320.0, dE = (lng - cLng) * 111320.0 * Math.cos(Math.toRadians(cLat));
        double dist = Math.hypot(dN, dE);
        if (dist > radius || dist < 8) return -1;
        double b = Math.toDegrees(Math.atan2(dE, dN)); if (b < 0) b += 360;
        return (int) (((b + 45) % 360) / 90);        // 315-45 N, 45-135 E, 135-225 S, 225-315 W
    }
    static double bearingTo(double lat, double lng, double cLat, double cLng) {   // direction from device towards the centre
        double dN = (cLat - lat), dE = (cLng - lng) * Math.cos(Math.toRadians(cLat));
        double b = Math.toDegrees(Math.atan2(dE, dN)); return b < 0 ? b + 360 : b;
    }
    private String hash(String id) {
        try { byte[] h = MessageDigest.getInstance("SHA-256").digest((salt + id).getBytes(StandardCharsets.UTF_8)); return String.format("%02x%02x%02x%02x", h[0], h[1], h[2], h[3]); }
        catch (Exception e) { return Integer.toHexString((salt + id).hashCode()); }
    }

    /** A real participating device reports. Only the approach, speed and time are stored - NOT the coordinates. */
    public synchronized String report(String deviceId, double lat, double lng, double speed, double heading, int manualRoad) {
        if (deviceId == null || deviceId.isEmpty() || deviceId.length() > 80 || Double.isNaN(speed) || speed < 0 || speed > 70) { realRejected++; return "invalid"; }
        int road;
        if (manualRoad >= 0) road = manualRoad;
        else {
            if (Double.isNaN(lat) || Double.isNaN(lng) || Math.abs(lat) > 90 || Math.abs(lng) > 180) { realRejected++; return "invalid"; }
            if (!centerSet) { realRejected++; return "junction-center-not-set"; }
            road = associate(lat, lng, centerLat, centerLng, radius);
            if (road < 0) { realRejected++; return "outside-radius"; }
            if (!Double.isNaN(heading) && speed > 1.5) {          // moving AWAY from the junction = not part of the queue
                double toCentre = bearingTo(lat, lng, centerLat, centerLng), diff = Math.abs(((heading - toCentre + 540) % 360) - 180);
                if (diff > 100) { realRejected++; return "moving-away"; }
            }
        }
        String h = hash(deviceId);
        for (int i = 0; i < 4; i++) if (i != road) real[i].remove(h);
        Probe p = real[road].computeIfAbsent(h, k -> new Probe()); p.speed = speed; p.ms = System.currentTimeMillis(); p.manual = manualRoad >= 0;
        realAccepted++; aggAt = 0;
        int total = 0; for (Map<String, Probe> m : real) total += m.size(); if (total > 2000) purge(real, 0);
        return "counted";
    }

    private void purge(Map<String, Probe>[] st, long ttl) {
        long now = System.currentTimeMillis();
        for (Map<String, Probe> m : st) m.values().removeIf(p -> now - p.ms > (ttl == 0 ? gpsTtlMs : ttl));
    }

    /** Called about once per second: GPS SIMULATION MODE generates fake probe observations (clearly labelled SIMULATED). */
    public synchronized void tick() {
        long now = System.currentTimeMillis(); if (now - lastTick < 1000) return; lastTick = now;
        purge(real, 5 * gpsTtlMs);
        if (!(usesGps() && gpsSource.equals("sim"))) { for (Map<String, Probe> s : sim) s.clear(); return; }
        for (int i = 0; i < 4; i++) {
            sim[i].clear();
            int lv = Math.max(0, Math.min(2, simLevel[i]));
            double vehicles = SIM_VEHICLES[lv] * (0.8 + 0.4 * rnd.nextDouble());
            int n = Math.max(1, (int) Math.round(vehicles * participation));
            for (int k = 0; k < n + 1; k++) {                       // the last one is a device driving AWAY (must be filtered out)
                boolean away = k == n;
                double dist = 12 + rnd.nextDouble() * (radius - 25), spd = away ? 9 + rnd.nextDouble() * 4 : SIM_SPEED[lv][0] + rnd.nextDouble() * (SIM_SPEED[lv][1] - SIM_SPEED[lv][0]);
                double b = Math.toRadians(BEARING[i]);                // synthetic position, virtual junction at (0,0)
                double lat = dist * Math.cos(b) / 111320.0, lng = dist * Math.sin(b) / 111320.0;
                double toCentre = bearingTo(lat, lng, 0, 0), heading = away ? (toCentre + 180) % 360 : toCentre;
                int road = associate(lat, lng, 0, 0, radius); if (road < 0) continue;
                if (away && spd > 1.5 && Math.abs(((heading - toCentre + 540) % 360) - 180) > 100) continue;   // same filter as real devices
                Probe p = new Probe(); p.speed = spd; p.ms = now; sim[road].put("sim-" + i + "-" + k, p);
            }
        }
        aggAt = 0;
    }

    private void refreshAgg() {
        long now = System.currentTimeMillis(); if (aggAt != 0 && now - aggAt < 300) return; aggAt = now;
        Map<String, Probe>[] st = gpsSource.equals("sim") ? sim : real;
        for (int i = 0; i < 4; i++) {
            Agg a = new Agg(); double sum = 0;
            for (Probe p : st[i].values()) {
                if (now - p.ms > gpsTtlMs) continue;
                a.devices++; sum += p.speed; if (p.manual) a.manual = true;
                if (p.speed < 1.4) a.stopped++; else if (p.speed < 4.2) a.slow++;
            }
            if (a.devices > 0) {
                double ff = 11, p = Math.max(0.02, participation), avg = sum / a.devices;
                a.avgKmh = avg * 3.6; a.estVehicles = a.devices / p;
                int moving = a.devices - a.stopped - a.slow;
                a.queueEq = (a.stopped + 0.5 * a.slow + 0.3 * moving) / p;        // vehicles that will want green soon
                a.density = 100 * Math.min(1, 0.6 * Math.min(1, a.estVehicles / 15.0) + 0.4 * (1 - Math.min(1, avg / ff)));
                a.level = levelOf(a.density); a.valid = true;
            }
            aggs[i] = a;
        }
    }
    static String levelOf(double score) { return score < 33 ? "LOW" : score < 66 ? "MODERATE" : "HEAVY"; }

    public synchronized Agg[] gpsAggregates() { refreshAgg(); return aggs.clone(); }
    public synchronized void clearReal() { for (Map<String, Probe> m : real) m.clear(); realAccepted = 0; realRejected = 0; aggAt = 0; event("Real GPS devices cleared"); }
    public synchronized int realDevicesLive() {
        long now = System.currentTimeMillis(); int n = 0;
        for (Map<String, Probe> m : real) for (Probe p : m.values()) if (now - p.ms <= gpsTtlMs) n++;
        return n;
    }
    public synchronized boolean gpsLive() { return gpsSource.equals("sim") ? (usesGps()) : realDevicesLive() > 0; }

    // ===================================================== FUSION
    /** One estimate per road: weighted average of the sources that are valid. Averaging (not adding) prevents double counting. */
    public synchronized Est[] estimate(Simulation s, int[] actual) {
        refreshAgg(); Est[] out = new Est[4];
        for (int i = 0; i < 4; i++) {
            Est e = new Est(); e.road = i;
            e.cam = camEst(i, s);
            Agg a = aggs[i]; e.gps = (gpsLive() && a != null && a.valid) ? Math.max(0, a.queueEq) : null;
            Double c = usesCamera() ? e.cam : null, g = usesGps() ? e.gps : null;
            if (c != null && g != null) { e.fused = (wCam * c + wGps * g) / (wCam + wGps); e.src = "CAMERA + GPS"; }
            else if (c != null) { e.fused = c; e.src = mode.equals("hybrid") ? "CAMERA only (GPS unavailable)" : "CAMERA"; }
            else if (g != null) { e.fused = g; e.src = mode.equals("hybrid") ? "GPS only (camera unavailable)" : (gpsSource.equals("sim") ? "GPS (SIMULATED)" : "GPS"); }
            else { e.fused = actual[i]; e.fallback = true; e.src = "NO DATA - junction sensors"; }
            e.used = (int) Math.round(e.fused);
            double sc = 100 * Math.min(1, e.used / 15.0);
            if (g != null && a.valid) sc = 0.6 * sc + 0.4 * (100 - Math.min(100, a.avgKmh / 39.6 * 100));
            e.density = sc; e.level = levelOf(sc);
            out[i] = e;
        }
        return out;
    }

    /** What the signal controller is told. Returns the actual queue when detection is off (or the controller is Fixed-time). */
    public synchronized int[] perceive(Simulation s, int[] actual) {
        if (!active() || !"adaptive".equals(s.kind)) { s.ctrl.detMode = null; s.rateOverride = null; s.perceived = null; return actual; }
        tick();
        s.rateOverride = (usesGps() && gpsSource.equals("sim")) ? new double[]{SIM_RATE[simLevel[0]], SIM_RATE[simLevel[1]], SIM_RATE[simLevel[2]], SIM_RATE[simLevel[3]]} : null;
        Est[] e = estimate(s, actual); int[] q = new int[4];
        s.ctrl.detMode = mode.toUpperCase();
        for (int i = 0; i < 4; i++) {
            q[i] = e[i].used; s.ctrl.srcNote[i] = e[i].src;
            if (!e[i].src.equals(lastSrc[i])) {
                if (lastSrc[i] != null || e[i].fallback) {
                    String m = NAMES[i] + ": source now " + e[i].src;
                    event(m); s.ctrl.log("Detection - " + m);
                }
                lastSrc[i] = e[i].src;
            }
        }
        s.perceived = q;
        return q;
    }
}
