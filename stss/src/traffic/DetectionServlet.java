package traffic;

import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.*;

/** /api/detect/* : receives camera counts and anonymous GPS reports, reports detection status as JSON. */
public class DetectionServlet extends HttpServlet {
    private Engine eng() { return (Engine) getServletContext().getAttribute("engine"); }
    private static String q(String s) { return "\"" + (s == null ? "" : s).replace("\\", "\\\\").replace("\"", "\\\"") + "\""; }
    private static String f(double v) { return String.format(Locale.US, "%.2f", v); }
    private void out(HttpServletResponse r, String json) throws IOException { r.setContentType("application/json;charset=UTF-8"); r.setHeader("Cache-Control", "no-store"); r.getWriter().write(json); }
    private void fail(HttpServletResponse r, int code, String msg) throws IOException { r.setStatus(code); out(r, "{\"error\":" + q(msg) + "}"); }
    private static int roadOf(String d) { return d == null ? -1 : Arrays.asList(Detection.D).indexOf(d.toUpperCase()); }
    private static double dbl(HttpServletRequest r, String k, double def) { try { String v = r.getParameter(k); return v == null || v.isEmpty() ? def : Double.parseDouble(v); } catch (NumberFormatException e) { return def; } }
    private static int cnt(HttpServletRequest r, String k) { try { return Math.max(0, Math.min(300, Integer.parseInt(r.getParameter(k)))); } catch (Exception e) { return 0; } }

    @Override protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!"/status".equals(req.getPathInfo())) { resp.sendError(404); return; }
        Engine e = eng(); synchronized (e) { out(resp, status(e)); }
    }

    @Override protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String p = req.getPathInfo() == null ? "" : req.getPathInfo(); Engine e = eng(); Detection d = e.det;
        try {
            switch (p) {
                case "/start": {
                    String m = req.getParameter("mode");
                    if (!"camera".equals(m) && !"gps".equals(m) && !"hybrid".equals(m)) { fail(resp, 400, "mode must be camera, gps or hybrid"); return; }
                    synchronized (e) {
                        d.setMode(m);
                        if (!"adaptive".equals(e.sim.kind)) { e.newSim("adaptive", e.sim.scenario); d.event("Switched to the ADAPTIVE controller (detection only drives adaptive signals)"); }
                    }
                    out(resp, "{\"ok\":true}"); break;
                }
                case "/stop": synchronized (e) { d.setMode("off"); e.sim.rateOverride = null; } out(resp, "{\"ok\":true}"); break;
                case "/weights": {
                    double c = dbl(req, "camera", -1);
                    if (c < 0 || c > 100) { fail(resp, 400, "camera weight must be 0-100"); return; }
                    d.setWeights(c, 100 - c); out(resp, "{\"ok\":true}"); break;
                }
                case "/camera": {   // browser sends the counts found by TensorFlow.js for the roads the camera could see
                    String layout = String.valueOf(req.getParameter("layout")); int saved = 0; double conf = Math.max(0, Math.min(1, dbl(req, "conf", 0)));
                    synchronized (e) {
                        for (int i = 0; i < 4; i++) {
                            String k = Detection.D[i];
                            if (!"1".equals(req.getParameter("o_" + k))) continue;      // road not visible to the camera: leave it alone
                            int car = cnt(req, "car_" + k), bike = cnt(req, "bike_" + k), bus = cnt(req, "bus_" + k), truck = cnt(req, "truck_" + k);
                            d.setCamera(i, car, bike, bus, truck, conf, e.sim, layout); saved++;
                            if ("1".equals(req.getParameter("sync"))) syncPicture(e.sim, i, car, bike, bus, truck);
                            try { Dao dao = (Dao) getServletContext().getAttribute("dao"); if (dao != null) dao.logDetection("camera", k, car + bike + bus + truck, car, bike, bus, truck, conf, layout); } catch (Exception ex) { /* logging only */ }
                        }
                    }
                    if (saved == 0) { fail(resp, 400, "No road was marked as observed"); return; }
                    out(resp, "{\"ok\":true,\"roads\":" + saved + ",\"active\":" + d.usesCamera() + "}"); break;
                }
                case "/camera/clear": synchronized (e) { d.clearCamera(); } out(resp, "{\"ok\":true}"); break;
                case "/gps/report": {   // one participating device. Coordinates are used only to pick the approach road and are NOT stored.
                    int manual = roadOf(req.getParameter("approach"));
                    String r = d.report(req.getParameter("device"), dbl(req, "lat", Double.NaN), dbl(req, "lng", Double.NaN), dbl(req, "speed", Double.NaN), dbl(req, "heading", Double.NaN), manual);
                    out(resp, "{\"ok\":" + r.equals("counted") + ",\"result\":" + q(r) + "}"); break;
                }
                case "/gps/config": {
                    String src = req.getParameter("source");
                    if (src != null) { if (!src.equals("sim") && !src.equals("real")) { fail(resp, 400, "source must be sim or real"); return; } if (!src.equals(d.gpsSource)) d.event("GPS source: " + (src.equals("sim") ? "SIMULATION" : "REAL devices")); d.gpsSource = src; }
                    if (req.getParameter("lat") != null && req.getParameter("lng") != null) {
                        double la = dbl(req, "lat", Double.NaN), ln = dbl(req, "lng", Double.NaN);
                        if (Double.isNaN(la) || Double.isNaN(ln) || Math.abs(la) > 90 || Math.abs(ln) > 180) { fail(resp, 400, "Invalid junction position"); return; }
                        d.centerLat = la; d.centerLng = ln; d.centerSet = true; d.event("Junction centre set for real GPS devices");
                    }
                    if (req.getParameter("radius") != null) d.radius = Math.max(30, Math.min(1000, dbl(req, "radius", d.radius)));
                    if (req.getParameter("participation") != null) d.participation = Math.max(0.02, Math.min(1, dbl(req, "participation", 25) / 100.0));
                    out(resp, "{\"ok\":true}"); break;
                }
                case "/gps/sim": {      // traffic level of each road in GPS simulation: 0 low, 1 moderate, 2 heavy
                    for (int i = 0; i < 4; i++) { String v = req.getParameter("l_" + Detection.D[i]); if (v != null) d.simLevel[i] = Math.max(0, Math.min(2, Integer.parseInt(v))); }
                    out(resp, "{\"ok\":true}"); break;
                }
                case "/gps/clear": d.clearReal(); out(resp, "{\"ok\":true}"); break;
                default: resp.sendError(404);
            }
        } catch (NumberFormatException ex) { fail(resp, 400, "Bad number in request"); }
        catch (IllegalArgumentException ex) { fail(resp, 400, ex.getMessage()); }
    }

    /** Camera "updates the traffic queues": vehicles the camera saw but the junction picture does not show yet are added (never removed). */
    private void syncPicture(Simulation s, int road, int car, int bike, int bus, int truck) {
        int total = car + bike + bus + truck, deficit = total - s.queue()[road]; if (deficit <= 0 || total == 0) return;
        int[] c = {car, bike, bus, truck}; String[] t = {"car", "bike", "bus", "truck"}; int left = deficit;
        for (int i = 0; i < 4 && left > 0; i++) { int n = Math.min(left, (int) Math.round(c[i] * (double) deficit / total)); s.addVehicles(road, t[i], n); left -= n; }
        if (left > 0) s.addVehicles(road, "car", left);
    }

    private String status(Engine e) {
        Detection d = e.det; Simulation s = e.sim; Controller c = s.ctrl;
        int[] actual = s.queue(); Detection.Est[] est = d.estimate(s, actual); Detection.Agg[] ag = d.gpsAggregates();
        StringBuilder b = new StringBuilder("{");
        b.append("\"mode\":").append(q(d.mode)).append(",\"active\":").append(d.active()).append(",\"controller\":").append(q(s.kind))
         .append(",\"gpsSource\":").append(q(d.gpsSource)).append(",\"weights\":{\"camera\":").append(Math.round(d.wCam * 100)).append(",\"gps\":").append(Math.round(d.wGps * 100)).append("}");
        b.append(",\"camera\":{\"ttl\":").append(d.camTtlMs / 1000).append(",\"dirs\":[");
        long now = System.currentTimeMillis();
        for (int i = 0; i < 4; i++) {
            Detection.Cam cm = d.cam[i]; if (i > 0) b.append(",");
            if (cm == null) { b.append("{\"observed\":false}"); continue; }
            long age = (now - cm.atMs) / 1000;
            b.append("{\"observed\":true,\"total\":").append(cm.total()).append(",\"car\":").append(cm.car).append(",\"bike\":").append(cm.bike).append(",\"bus\":").append(cm.bus).append(",\"truck\":").append(cm.truck)
             .append(",\"conf\":").append(f(cm.conf)).append(",\"ageSec\":").append(age).append(",\"valid\":").append(est[i].cam != null).append(",\"layout\":").append(q(cm.layout)).append("}");
        }
        b.append("]},\"gps\":{\"simulated\":").append(d.gpsSource.equals("sim")).append(",\"live\":").append(d.gpsLive()).append(",\"participation\":").append(Math.round(d.participation * 100))
         .append(",\"radius\":").append((int) d.radius).append(",\"centerSet\":").append(d.centerSet).append(",\"realDevices\":").append(d.realDevicesLive())
         .append(",\"accepted\":").append(d.realAccepted).append(",\"rejected\":").append(d.realRejected).append(",\"levels\":[").append(d.simLevel[0]).append(",").append(d.simLevel[1]).append(",").append(d.simLevel[2]).append(",").append(d.simLevel[3]).append("],\"dirs\":[");
        for (int i = 0; i < 4; i++) {      // aggregated only: no device ids, no coordinates
            Detection.Agg a = ag[i]; if (i > 0) b.append(",");
            b.append("{\"devices\":").append(a.devices).append(",\"stopped\":").append(a.stopped).append(",\"slow\":").append(a.slow).append(",\"avgKmh\":").append(f(a.avgKmh)).append(",\"estVehicles\":").append(f(a.estVehicles))
             .append(",\"density\":").append(f(a.density)).append(",\"level\":").append(q(a.level)).append(",\"valid\":").append(a.valid).append(",\"manual\":").append(a.manual).append("}");
        }
        b.append("]},\"roads\":[");
        for (int i = 0; i < 4; i++) {
            Detection.Est x = est[i]; if (i > 0) b.append(",");
            b.append("{\"cam\":").append(x.cam == null ? "null" : f(x.cam)).append(",\"gps\":").append(x.gps == null ? "null" : f(x.gps)).append(",\"used\":").append(x.used)
             .append(",\"src\":").append(q(x.src)).append(",\"fallback\":").append(x.fallback).append(",\"density\":").append(f(x.density)).append(",\"level\":").append(q(x.level)).append(",\"actual\":").append(actual[i]).append("}");
        }
        b.append("],\"decision\":{\"active\":").append(c.active).append(",\"phase\":").append(q(c.phase)).append(",\"remaining\":").append(f(c.remaining())).append(",\"planned\":").append(f(c.planned)).append(",\"reason\":").append(q(c.explain)).append("},\"events\":[");
        List<String> ev = d.events(); for (int i = 0; i < ev.size() && i < 12; i++) b.append(i > 0 ? "," : "").append(q(ev.get(i)));
        return b.append("]}").toString();
    }
}
