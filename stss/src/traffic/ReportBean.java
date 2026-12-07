package traffic;

/** JavaBean (getters) used by report.jsp through Expression Language, e.g. ${bean.avgWait}. */
public class ReportBean {
    private final double avgWait; private final int processed, arrived, switches; private final String scenario, controller;
    public ReportBean(Simulation s) {
        avgWait = Math.round(s.avgWait() * 10) / 10.0; processed = s.totalProcessed(); arrived = s.totalArrived();
        switches = s.ctrl.switches; scenario = s.scenario; controller = s.kind;
    }
    public double getAvgWait() { return avgWait; }
    public int getProcessed() { return processed; }
    public int getArrived() { return arrived; }
    public int getSwitches() { return switches; }
    public String getScenario() { return scenario; }
    public String getController() { return controller; }
}
