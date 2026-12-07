package traffic;

import java.util.*;

/** Four-way junction simulation. Vehicles go straight, one lane per direction. Time step 0.1 s. */
public class Simulation {
    public static final double STOP = 69, TOTAL = 150, BOX0 = 71, BOX1 = 79, DT = 0.1, ACC = 2.5, BRAKE = 3.5;
    public static final String[] SCEN_KEYS = {"balanced", "rush", "busyN", "night"};
    public static final String[] SCEN_LABELS = {"Balanced traffic", "Rush hour (N-S heavy)", "One busy road (North)", "Late night (light)"};
    public static final double[][] RATES = {{3, 3, 3, 3}, {6, 2, 5, 2}, {7, 1.5, 1.5, 1.5}, {1, 0.7, 1, 0.7}}; // vehicles per minute

    public final Settings set;
    public Controller ctrl;
    public String scenario;
    public double t = 0;
    public List<LinkedList<Vehicle>> lanes = new ArrayList<>();
    public List<LinkedList<double[]>> backlog = new ArrayList<>(); // {typeCode, arrivalTime}
    public Random[] rnd = new Random[4];
    public double[] nextArrival = new double[4];
    public int nextId = 0;
    public int[] arrived = new int[4], processed = new int[4];
    public double waitSum = 0, maxWait = 0;
    public int conflicts = 0;
    public List<Double> waits = new ArrayList<>();
    /** Per-road waiting times (s) of vehicles that crossed the stop line. */
    public List<List<Double>> roadWaits = new ArrayList<>();
    /** Per-road paired observations {vehicles crossed, average wait of those vehicles} for each completed PAIR_SECS interval. */
    public List<List<double[]>> pairs = new ArrayList<>();
    public static final double PAIR_SECS = 30;
    private int[] crossInt = new int[4];
    private double[] waitInt = new double[4];
    private double nextPair = PAIR_SECS;
    public final String kind;
    public long seed;
    public Detection det;            // camera/GPS detection layer (null for headless experiments)
    public double[] rateOverride;    // GPS simulation can drive the animation's arrival rates
    public int[] perceived;          // what the controller was told on the last step (null = real queue)

    public Simulation(Settings set, String kind, String scenario, long seed) {
        this.set = set; this.kind = kind; this.scenario = scenario; this.seed = seed; reset();
    }

    public void reset() {
        ctrl = new Controller(kind, set);
        t = 0; nextId = 0; waitSum = 0; maxWait = 0; conflicts = 0; nextPair = PAIR_SECS;
        lanes.clear(); backlog.clear(); waits.clear(); roadWaits.clear(); pairs.clear();
        for (int i = 0; i < 4; i++) {
            lanes.add(new LinkedList<>()); backlog.add(new LinkedList<>()); roadWaits.add(new ArrayList<>()); pairs.add(new ArrayList<>()); crossInt[i] = 0; waitInt[i] = 0;
            rnd[i] = new Random(seed * 31 + i); arrived[i] = 0; processed[i] = 0; nextArrival[i] = gap(i);
        }
    }

    double rate(int i) { if (rateOverride != null) return rateOverride[i]; int k = Arrays.asList(SCEN_KEYS).indexOf(scenario); return RATES[Math.max(k, 0)][i]; }
    /** Poisson process: time between arrivals is exponential with mean 60/rate seconds. */
    double gap(int i) { return -Math.log(1 - rnd[i].nextDouble()) * 60.0 / rate(i); }
    String randomType(Random r) { double x = r.nextDouble(); return x < 0.62 ? "car" : x < 0.82 ? "bike" : x < 0.89 ? "bus" : "truck"; }
    static final String[] TYPES = {"car", "bike", "bus", "truck"};

    public void addTraffic(int road, int n) { for (int i = 0; i < n; i++) { backlog.get(road).add(new double[]{Arrays.asList(TYPES).indexOf(randomType(rnd[road])), t}); arrived[road]++; } }

    /** Add vehicles of one type (used when a camera detects vehicles that the junction picture does not show yet). */
    public void addVehicles(int road, String type, int n) { int k = Arrays.asList(TYPES).indexOf(type); if (k < 0) return; for (int i = 0; i < n; i++) { backlog.get(road).add(new double[]{k, t}); arrived[road]++; } }

    public int[] queue() {
        int[] q = new int[4];
        for (int i = 0; i < 4; i++) { for (Vehicle v : lanes.get(i)) if (!v.crossed) q[i]++; q[i] += backlog.get(i).size(); }
        return q;
    }

    private boolean permitted(Vehicle v, String sig) {
        if (sig.equals("GREEN")) return true;
        if (sig.equals("YELLOW")) return v.speed >= 4 && v.speed * v.speed / (2 * 3.5) > STOP - v.pos; // too close to stop safely
        return false;
    }

    public void step() {
        int[] q = queue();
        if (det != null) q = det.perceive(this, q);   // detection layer decides what the controller "sees"
        ctrl.step(DT, q);
        t += DT;
        for (int i = 0; i < 4; i++) {
            while (nextArrival[i] <= t) {            // new arrival
                backlog.get(i).add(new double[]{Arrays.asList(TYPES).indexOf(randomType(rnd[i])), nextArrival[i]});
                arrived[i]++; nextArrival[i] += gap(i);
            }
        }
        for (int i = 0; i < 4; i++) {
            LinkedList<Vehicle> lane = lanes.get(i);
            if (!backlog.get(i).isEmpty() && (lane.isEmpty() || lane.getLast().pos - lane.getLast().len > 4)) {
                double[] b = backlog.get(i).removeFirst();
                Vehicle v = new Vehicle(nextId++, i, TYPES[(int) b[0]], t - b[1]); v.speed = 6; lane.add(v);
            }
            String sig = ctrl.signal(i);
            Vehicle lead = null;
            for (Vehicle v : lane) {
                double gap = lead == null ? 1e9 : lead.pos - lead.len - v.pos - 2.0;     // free space ahead
                boolean mustStop = v.pos < STOP && !permitted(v, sig);
                if (mustStop) gap = Math.min(gap, STOP - v.pos - 0.3);                  // red light acts like a wall
                double vSafe = Math.sqrt(2 * BRAKE * Math.max(gap, 0));                 // fastest speed that still lets it stop
                v.speed = Math.min(Math.min(v.maxSpeed, v.speed + ACC * DT), vSafe);
                double np = v.pos + v.speed * DT;
                if (mustStop) np = Math.min(np, STOP);
                if (lead != null) np = Math.min(np, lead.pos - lead.len - 0.3);
                v.pos = Math.max(np, v.pos);
                if (!v.crossed) {
                    if (v.pos > STOP + 0.05) { v.crossed = true; processed[i]++; waitSum += v.wait; maxWait = Math.max(maxWait, v.wait); if (waits.size() < 5000) waits.add(v.wait);
                        if (roadWaits.get(i).size() < 5000) roadWaits.get(i).add(v.wait); crossInt[i]++; waitInt[i] += v.wait; }
                    else if (v.speed < 0.5) v.wait += DT;
                }
                lead = v;
            }
            while (!lane.isEmpty() && lane.getFirst().pos - lane.getFirst().len > TOTAL) lane.removeFirst();
        }
        int inBox = 0;                                // safety check: vehicles of 2 roads inside the junction box?
        for (int i = 0; i < 4; i++) { boolean in = false; for (Vehicle v : lanes.get(i)) if (v.pos > BOX0 && v.pos - v.len < BOX1) in = true; if (in) inBox++; }
        if (inBox > 1) conflicts++;
        if (t >= nextPair) {   // close the interval: one (volume, average wait) pair per road; skipped when no vehicle crossed (average undefined)
            nextPair += PAIR_SECS;
            for (int i = 0; i < 4; i++) { if (crossInt[i] > 0 && pairs.get(i).size() < 5000) pairs.get(i).add(new double[]{crossInt[i], waitInt[i] / crossInt[i]}); crossInt[i] = 0; waitInt[i] = 0; }
        }
    }

    /** Average waiting time of ALL vehicles that have arrived (served ones + still waiting). */
    public double avgWait() {
        double s = waitSum; int n = 0;
        for (int p : processed) n += p;
        for (int i = 0; i < 4; i++) { for (Vehicle v : lanes.get(i)) if (!v.crossed) { s += v.wait; n++; } for (double[] b : backlog.get(i)) { s += t - b[1]; n++; } }
        return n == 0 ? 0 : s / n;
    }
    public int totalProcessed() { int n = 0; for (int p : processed) n += p; return n; }
    public int totalArrived() { int n = 0; for (int p : arrived) n += p; return n; }

    /** Fast run without screen, used by Statistics page and the comparison. Returns {avgWait, processed, arrived}. */
    public static double[] runHeadless(Settings set, String kind, String scenario, long seed, double seconds) {
        Simulation s = new Simulation(set, kind, scenario, seed);
        int steps = (int) (seconds / DT);
        for (int i = 0; i < steps; i++) s.step();
        return new double[]{s.avgWait(), s.totalProcessed(), s.totalArrived(), s.conflicts + s.ctrl.violations};
    }
}
