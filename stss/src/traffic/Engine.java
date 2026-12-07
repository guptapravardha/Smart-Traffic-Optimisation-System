package traffic;

/** Runs the live simulation in a background thread (started by AppListener). Shared through ServletContext. */
public class Engine implements Runnable {
    public final Settings set = new Settings();
    public final Detection det = new Detection();
    public Simulation sim = new Simulation(set, "adaptive", "balanced", 11);
    { sim.det = det; }

    /** New simulation that keeps the detection layer attached. */
    public synchronized void newSim(String kind, String scenario) { sim = new Simulation(set, kind, scenario, 11); sim.det = det; }
    public volatile boolean running = true, alive = true;
    public volatile double speed = 1;
    private double acc = 0;

    public void run() {
        while (alive) {
            try { Thread.sleep(50); } catch (InterruptedException e) { return; }
            det.tick();                       // GPS simulation + housekeeping (about once per second)
            if (!running) continue;
            synchronized (this) {
                acc += 0.05 * speed / Simulation.DT;
                while (acc >= 1) { sim.step(); acc -= 1; }
            }
        }
    }
}
