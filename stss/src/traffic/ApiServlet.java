package traffic;

import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.atomic.*;

/** Main Servlet: handles all /api/* requests (doGet / doPost) and answers in JSON. */
public class ApiServlet extends HttpServlet {
    static final String[] D = {"N", "E", "S", "W"};
    private long initTime;

    @Override public void init() { initTime = System.currentTimeMillis(); }   // servlet life cycle: init -> service -> destroy

    private Engine eng() { return (Engine) getServletContext().getAttribute("engine"); }
    private static String q(String s) { return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""; }
    private static String f(double v) { return String.format(Locale.US, "%.2f", v); }
    private static String arr(double[] a) { StringBuilder b = new StringBuilder("["); for (int i = 0; i < a.length; i++) b.append(i > 0 ? "," : "").append(f(a[i])); return b.append("]").toString(); }
    private static String arr(int[] a) { StringBuilder b = new StringBuilder("["); for (int i = 0; i < a.length; i++) b.append(i > 0 ? "," : "").append(a[i]); return b.append("]").toString(); }
    private static String arr(List<?> a) { StringBuilder b = new StringBuilder("["); for (int i = 0; i < a.size(); i++) b.append(i > 0 ? "," : "").append(a.get(i)); return b.append("]").toString(); }

    private void out(HttpServletResponse r, String json) throws IOException {
        r.setContentType("application/json;charset=UTF-8"); r.setHeader("Cache-Control", "no-store"); r.getWriter().write(json);
    }

    @Override protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String p = req.getPathInfo() == null ? "" : req.getPathInfo();
        Engine e = eng();
        switch (p) {
            case "/state": synchronized (e) { out(resp, state(e)); } break;
            case "/algo": synchronized (e) { out(resp, algo(e.sim)); } break;
            case "/bench": out(resp, bench()); break;
            case "/stats/live": synchronized (e) { out(resp, live(e.sim, req.getParameter("road"))); } break;
            case "/stats/quartiles": synchronized (e) { out(resp, quartiles(e.sim, req.getParameter("road"))); } break;
            case "/stats/correlation": synchronized (e) { out(resp, correlation(e.sim, req.getParameter("road"))); } break;
            case "/mcu": synchronized (e) { out(resp, mcu(e.sim)); } break;
            case "/j2ee": out(resp, j2ee(req)); break;
            default: resp.sendError(404);
        }
    }

    @Override protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String p = req.getPathInfo() == null ? "" : req.getPathInfo();
        Engine e = eng(); HttpSession ses = req.getSession();
        switch (p) {
            case "/login": {
                boolean ok = "operator".equals(req.getParameter("user")) && "traffic123".equals(req.getParameter("pass"));
                if (ok) ses.setAttribute("user", "operator");
                out(resp, "{\"ok\":" + ok + "}"); break;
            }
            case "/logout": ses.invalidate(); out(resp, "{\"ok\":true}"); break;
            case "/save": {
                try {
                    Dao dao = (Dao) getServletContext().getAttribute("dao");
                    synchronized (e) { dao.insert(e.sim.scenario, e.sim.kind, (int) e.sim.t, e.sim.totalArrived(), e.sim.totalProcessed(), e.sim.avgWait(), e.sim.ctrl.switches, e.det.mode); }
                    out(resp, "{\"ok\":true,\"rows\":" + dao.count() + "}");
                } catch (Exception ex) { resp.setStatus(500); out(resp, "{\"error\":" + q(ex.toString()) + "}"); }
                break;
            }
            case "/sim": {
                String a = req.getParameter("action"); if (a == null) a = "";
                synchronized (e) {
                    switch (a) {
                        case "start": e.running = true; break;
                        case "pause": e.running = false; break;
                        case "reset": e.sim.reset(); break;
                        case "add": { String d = req.getParameter("dir"); int n = Integer.parseInt(req.getParameter("n"));
                            for (int i = 0; i < 4; i++) if ("ALL".equals(d) || D[i].equals(d)) e.sim.addTraffic(i, Math.max(1, Math.min(40, n))); break; }
                        case "scenario": e.sim.scenario = req.getParameter("value"); e.sim.reset(); break;
                        case "controller": { String k = "fixed".equals(req.getParameter("value")) ? "fixed" : "adaptive"; String sc = e.sim.scenario;
                            e.newSim(k, sc); break; }
                        case "speed": e.speed = Math.max(0.5, Math.min(10, Double.parseDouble(req.getParameter("value")))); break;
                        case "request": {
                            if (ses.getAttribute("user") == null) { resp.setStatus(403); out(resp, "{\"error\":\"Log in as operator first (header button).\"}"); return; }
                            e.sim.ctrl.request(Arrays.asList(D).indexOf(req.getParameter("dir"))); break; }
                        case "settings": {
                            Settings s = e.set;
                            s.minGreen = num(req, "minGreen", s.minGreen, 3, 60); s.maxGreen = Math.max(s.minGreen, num(req, "maxGreen", s.maxGreen, 5, 120));
                            s.yellow = num(req, "yellow", s.yellow, 1, 8); s.allRed = num(req, "allRed", s.allRed, 1, 6);
                            s.fixedGreen = num(req, "fixedGreen", s.fixedGreen, 5, 90); s.maxWait = num(req, "maxWait", s.maxWait, 20, 300); break; }
                        default: resp.sendError(400); return;
                    }
                }
                out(resp, "{\"ok\":true}"); break;
            }
            default: resp.sendError(404);
        }
    }

    private static double num(HttpServletRequest r, String k, double def, double lo, double hi) {
        String v = r.getParameter(k); if (v == null) return def;
        try { return Math.max(lo, Math.min(hi, Double.parseDouble(v))); } catch (NumberFormatException ex) { return def; }
    }

    // ------------------------------------------------------------ JSON builders
    private String state(Engine e) {
        Simulation s = e.sim; Controller c = s.ctrl; StringBuilder b = new StringBuilder("{");
        b.append("\"t\":").append(f(s.t)).append(",\"running\":").append(e.running).append(",\"speed\":").append(e.speed)
         .append(",\"scenario\":").append(q(s.scenario)).append(",\"controller\":").append(q(s.kind));
        b.append(",\"signals\":[");
        for (int i = 0; i < 4; i++) b.append(i > 0 ? "," : "").append(q(c.signal(i)));
        b.append("],\"phase\":").append(q(c.phase)).append(",\"active\":").append(c.active).append(",\"remaining\":").append(f(c.remaining()))
         .append(",\"planned\":").append(f(c.planned)).append(",\"explain\":").append(q(c.explain)).append(",\"queue\":").append(arr(s.queue()));
        b.append(",\"det\":{\"mode\":").append(q(e.det.mode)).append(",\"perceived\":").append(s.perceived == null ? "null" : arr(s.perceived)).append("}");
        b.append(",\"idle\":").append(arr(c.idle)).append(",\"greenTotal\":").append(arr(c.greenTotal)).append(",\"requested\":").append(c.requested);
        b.append(",\"veh\":[");
        boolean first = true;
        for (int i = 0; i < 4; i++) for (Vehicle v : s.lanes.get(i)) {
            b.append(first ? "" : ",").append("[").append(v.id).append(",").append(i).append(",").append(q(v.type)).append(",").append(f(v.pos)).append(",").append(f(v.speed)).append(",").append(v.len).append("]"); first = false; }
        b.append("],\"m\":{\"arrived\":").append(s.totalArrived()).append(",\"processed\":").append(s.totalProcessed()).append(",\"avgWait\":").append(f(s.avgWait()))
         .append(",\"maxWait\":").append(f(s.maxWait)).append(",\"switches\":").append(c.switches).append(",\"conflicts\":").append(s.conflicts)
         .append(",\"violations\":").append(c.violations).append(",\"processedBy\":").append(arr(s.processed)).append(",\"arrivedBy\":").append(arr(s.arrived)).append("}");
        List<String> lg = new ArrayList<>(); for (String x : c.log) { lg.add(q(x)); if (lg.size() >= 12) break; }
        b.append(",\"log\":").append(arr(lg));
        b.append(",\"set\":{\"minGreen\":").append(e.set.minGreen).append(",\"maxGreen\":").append(e.set.maxGreen).append(",\"yellow\":").append(e.set.yellow)
         .append(",\"allRed\":").append(e.set.allRed).append(",\"fixedGreen\":").append(e.set.fixedGreen).append(",\"maxWait\":").append(e.set.maxWait).append("}}");
        return b.toString();
    }

    private String algo(Simulation s) {
        Controller c = s.ctrl; int[] q = s.queue(); double[] sc = new double[4];
        for (int i = 0; i < 4; i++) { sc[i] = 100 * (0.6 * Math.min(1, q[i] / 12.0) + 0.4 * Math.min(1, c.idle[i] / s.set.maxWait)); if (q[i] == 0) sc[i] *= 0.2; }
        int[] order = MergeSort.sortDesc(sc);
        return "{\"queue\":" + arr(q) + ",\"idle\":" + arr(c.idle) + ",\"score\":" + arr(sc) + ",\"order\":" + arr(order) + ",\"comparisons\":" + MergeSort.comparisons
                + ",\"kind\":" + q(s.kind) + ",\"explain\":" + q(c.explain) + ",\"lastComparisons\":" + c.sortComparisons + "}";
    }

    private String bench() {
        int[] ns = {8, 16, 32, 64, 128, 256, 512, 1024, 2048}; Random r = new Random(1);
        List<Long> m = new ArrayList<>(), bb = new ArrayList<>();
        for (int n : ns) { double[] a = new double[n]; for (int i = 0; i < n; i++) a[i] = r.nextDouble(); MergeSort.sortDesc(a); m.add(MergeSort.comparisons); bb.add(MergeSort.bubbleComparisons(a)); }
        return "{\"n\":" + arr(ns) + ",\"merge\":" + arr(m) + ",\"bubble\":" + arr(bb) + "}";
    }

    private String live(Simulation s, String roadP) {
        List<Double> w = new ArrayList<>(s.waits); int n = w.size();
        int[] hist = new int[13]; for (double x : w) hist[(int) Math.min(12, x / 5)]++;
        return "{\"n\":" + n + ",\"mean\":" + f(StatsUtil.mean(w)) + ",\"median\":" + f(StatsUtil.median(w)) + ",\"variance\":" + f(StatsUtil.variance(w))
                + ",\"sd\":" + f(StatsUtil.sd(w)) + ",\"ci\":" + f(StatsUtil.ci95(w)) + ",\"hist\":" + arr(hist) + "}";
    }

    /** road param: 0..3 = one road, anything else = all roads pooled. */
    private static int roadOf(String p) { try { int r = Integer.parseInt(p); return r >= 0 && r <= 3 ? r : -1; } catch (Exception ex) { return -1; } }

    private String quartiles(Simulation s, String roadP) {
        int road = roadOf(roadP); List<Double> w = new ArrayList<>();
        if (road < 0) for (List<Double> l : s.roadWaits) w.addAll(l); else w.addAll(s.roadWaits.get(road));
        int n = w.size(), need = 5;
        if (n < need) return "{\"road\":" + road + ",\"n\":" + n + ",\"need\":" + need + ",\"ok\":false}";
        Collections.sort(w);
        double q1 = StatsUtil.percentile(w, 25), q2 = StatsUtil.percentile(w, 50), q3 = StatsUtil.percentile(w, 75), p90 = StatsUtil.percentile(w, 90);
        return "{\"road\":" + road + ",\"n\":" + n + ",\"need\":" + need + ",\"ok\":true,\"q1\":" + f(q1) + ",\"q2\":" + f(q2) + ",\"q3\":" + f(q3)
                + ",\"p25\":" + f(q1) + ",\"p50\":" + f(q2) + ",\"p75\":" + f(q3) + ",\"p90\":" + f(p90) + ",\"iqr\":" + f(q3 - q1)
                + ",\"min\":" + f(w.get(0)) + ",\"max\":" + f(w.get(n - 1)) + "}";
    }

    private String correlation(Simulation s, String roadP) {
        int road = roadOf(roadP); List<Double> x = new ArrayList<>(), y = new ArrayList<>();
        for (int i = 0; i < 4; i++) if (road < 0 || road == i) for (double[] p : s.pairs.get(i)) { x.add(p[0]); y.add(p[1]); }
        int n = x.size(), need = 5;
        String head = "{\"road\":" + road + ",\"n\":" + n + ",\"need\":" + need + ",\"interval\":" + (int) Simulation.PAIR_SECS;
        if (n < need) return head + ",\"ok\":false,\"reason\":\"count\"}";
        double[] r = StatsUtil.pearson(x, y);
        StringBuilder pts = new StringBuilder("[");
        for (int i = 0; i < n; i++) pts.append(i > 0 ? "," : "").append("[").append(f(x.get(i))).append(",").append(f(y.get(i))).append("]");
        pts.append("]");
        if (Double.isNaN(r[0])) return head + ",\"ok\":false,\"reason\":\"flat\",\"points\":" + pts + "}";
        return head + ",\"ok\":true,\"r\":" + String.format(Locale.US, "%.4f", r[0]) + ",\"b\":" + String.format(Locale.US, "%.4f", r[1]) + ",\"a\":" + String.format(Locale.US, "%.4f", r[2])
                + ",\"points\":" + pts + "}";
    }

    private String mcu(Simulation s) {
        Controller c = s.ctrl; int p1 = 0, p2 = 0; StringBuilder leds = new StringBuilder("[");
        for (int i = 0; i < 4; i++) {
            String sg = c.signal(i); int bits = sg.equals("RED") ? 1 : sg.equals("YELLOW") ? 2 : 4;
            if (i < 2) p1 |= bits << (3 * i); else p2 |= bits << (3 * (i - 2));
            leds.append(i > 0 ? "," : "").append(q(sg));
        }
        int[] queue = s.queue(); StringBuilder ir = new StringBuilder("[");
        for (int i = 0; i < 4; i++) ir.append(i > 0 ? "," : "").append(queue[i] > 0 ? 1 : 0);
        return "{\"leds\":" + leds + "],\"p1\":" + p1 + ",\"p2\":" + p2 + ",\"ir\":" + ir + "],\"digit\":" + (int) Math.ceil(c.remaining()) + ",\"phase\":" + q(c.phase) + ",\"active\":" + c.active + "}";
    }

    @SuppressWarnings("unchecked")
    private String j2ee(HttpServletRequest req) {
        HttpSession s = req.getSession();
        long reqs = ((AtomicLong) getServletContext().getAttribute("requests")).get();
        List<String> rec = new ArrayList<>(); for (String x : (java.util.concurrent.ConcurrentLinkedDeque<String>) getServletContext().getAttribute("recent")) rec.add(q(x));
        int rows = -1; String err = "";
        try { rows = ((Dao) getServletContext().getAttribute("dao")).count(); } catch (Exception ex) { err = String.valueOf(ex); }
        return "{\"server\":" + q(getServletContext().getServerInfo()) + ",\"servlet\":" + q(getServletContext().getServletContextName() == null ? "traffic" : getServletContext().getServletContextName())
                + ",\"requests\":" + reqs + ",\"sessions\":" + AppListener.sessions.get() + ",\"sessionId\":" + q(s.getId().substring(0, 8) + "...") + ",\"user\":" + q(String.valueOf(s.getAttribute("user")))
                + ",\"servletUptime\":" + (System.currentTimeMillis() - initTime) / 1000 + ",\"startedAt\":" + q(String.valueOf(getServletContext().getAttribute("startedAt")))
                + ",\"dbRows\":" + rows + ",\"dbError\":" + q(err) + ",\"recent\":" + arr(rec) + "}";
    }
}
