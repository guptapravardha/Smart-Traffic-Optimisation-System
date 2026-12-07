package traffic;

import java.util.*;

/**
 * Signal controller. Cycle:  GREEN -> YELLOW -> ALL-RED -> next GREEN.
 * Only ONE road is ever green, so two roads can never cross each other.
 * kind = "fixed"    : every road gets the same green, in order N,E,S,W (traditional signal)
 * kind = "adaptive" : GREEDY choice - the road with the highest priority score gets the next green.
 */
public class Controller {
    public static final String[] NAMES = {"North", "East", "South", "West"};
    public final String kind;
    final Settings s;
    public String phase = "ALLRED";
    public int active = -1;
    public double t = 0, planned = 0, clock = 0, allRedLen;
    public double[] idle = new double[4], greenTotal = new double[4], score = new double[4];
    public int[] greenCount = new int[4], order = {0, 1, 2, 3};
    public int switches = 0, rr = -1, requested = -1, violations = 0;
    public long sortComparisons = 0;
    public String explain = "Starting: all-red clearance before first green.";
    public LinkedList<String> log = new LinkedList<>();
    private double emptyTime = 0;
    /** Set by Detection when camera/GPS drives this controller (null = junction's own sensors). */
    public String detMode = null;
    public String[] srcNote = new String[4];

    public Controller(String kind, Settings s) { this.kind = kind; this.s = s; allRedLen = s.allRed; }

    public String signal(int road) {
        if (road != active) return "RED";
        return phase.equals("GREEN") ? "GREEN" : phase.equals("YELLOW") ? "YELLOW" : "RED";
    }

    public double remaining() {
        if (phase.equals("GREEN")) return Math.max(0, Math.min(planned, s.maxGreen) - t);
        if (phase.equals("YELLOW")) return Math.max(0, s.yellow - t);
        return Math.max(0, allRedLen - t);
    }

    void log(String m) { log.addFirst(String.format("%3.0fs  %s", clock, m)); while (log.size() > 40) log.removeLast(); }

    /** Operator asks for a road. It is served only after min green, yellow and all-red (safety rules). */
    public void request(int road) { requested = road; log("Operator requested " + NAMES[road] + " next"); }

    /** queue[i] = number of vehicles waiting on road i. Called every 0.1 s. */
    public void step(double dt, int[] queue) {
        clock += dt; t += dt;
        for (int i = 0; i < 4; i++) if (!(active == i && !phase.equals("ALLRED"))) idle[i] += dt;
        if (phase.equals("GREEN")) {
            if (t >= s.maxGreen - 1e-9) endGreen("maximum green reached");
            else if (t >= s.minGreen) {
                if (kind.equals("fixed")) { if (t >= s.fixedGreen) endGreen("fixed time over"); }
                else {
                    if (requested >= 0 && requested != active) endGreen("operator request");
                    else {
                        emptyTime = queue[active] == 0 ? emptyTime + dt : 0;
                        if (emptyTime >= 2.5) endGreen("road is empty (gap-out)");
                        else if (t >= planned) endGreen("planned green used");
                    }
                }
            }
        } else if (phase.equals("YELLOW")) {
            if (t >= s.yellow) { phase = "ALLRED"; t = 0; allRedLen = s.allRed; }
        } else if (t >= allRedLen) choose(queue);
    }

    private void endGreen(String why) {
        if (t < s.minGreen - 0.11 || t > s.maxGreen + 0.11) violations++;
        greenTotal[active] += t; greenCount[active]++;
        phase = "YELLOW"; t = 0;
        log("YELLOW on " + NAMES[active] + " (" + why + ")");
    }

    private void choose(int[] q) {
        int pick;
        if (kind.equals("fixed")) {
            rr = (rr + 1) % 4; pick = rr; planned = s.fixedGreen;
            explain = "Fixed-time plan: " + NAMES[pick] + " gets " + (int) s.fixedGreen + " s, always in order N-E-S-W.";
        } else {
            // priority score = 100 x (0.6 x queue/12 + 0.4 x waiting/maxWait)   (0.2 factor if nobody is waiting)
            for (int i = 0; i < 4; i++) {
                score[i] = 100 * (0.6 * Math.min(1, q[i] / 12.0) + 0.4 * Math.min(1, idle[i] / s.maxWait));
                if (q[i] == 0) score[i] *= 0.2;
            }
            order = MergeSort.sortDesc(score);          // ADA: merge sort of the 4 roads
            sortComparisons = MergeSort.comparisons;
            pick = order[0];                            // ADA: greedy choice = best score
            String why;
            if (detMode == null) why = String.format("highest score %.1f (queue %d, waited %.0fs)", score[pick], q[pick], idle[pick]);
            else {
                boolean longest = true; for (int i = 0; i < 4; i++) if (idle[i] > idle[pick] + 0.05) longest = false;
                why = String.format("it has the highest estimated traffic density%s - score %.1f (about %d vehicle(s) from %s, waited %.0fs)", longest ? " and longest waiting time" : "", score[pick], q[pick], srcNote[pick], idle[pick]);
            }
            for (int i = 0; i < 4; i++)                 // starvation guard (aging): never let a road wait too long
                if (i != active && q[i] > 0 && idle[i] >= s.maxWait) { pick = i; why = "FAIRNESS: waited " + (int) idle[i] + "s (limit " + (int) s.maxWait + "s)"; break; }
            if (requested >= 0) { pick = requested; why = "operator request"; }
            planned = Math.max(s.minGreen, Math.min(s.maxGreen, Math.round(s.minGreen + 2 * Math.max(0, q[pick] - 2))));
            explain = NAMES[pick] + (why.startsWith("it has") ? " selected because " : " selected: ") + why + ". Green time = " + (int) s.minGreen + " + 2 x (" + q[pick] + " - 2) = " + (int) planned + " s (limits " + (int) s.minGreen + "-" + (int) s.maxGreen + ").";
        }
        requested = -1;
        active = pick; phase = "GREEN"; t = 0; emptyTime = 0; idle[pick] = 0; switches++;
        log("GREEN on " + NAMES[pick] + " for up to " + (int) planned + "s");
    }
}
