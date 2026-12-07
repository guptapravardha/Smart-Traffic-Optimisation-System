package traffic;

import java.util.*;

/** Statistics: mean, median, variance, standard deviation, confidence interval, quartiles/percentiles, Karl Pearson correlation, least-squares regression. */
public class StatsUtil {
    public static double mean(List<Double> x) { double s = 0; for (double v : x) s += v; return x.isEmpty() ? 0 : s / x.size(); }
    public static double median(List<Double> x) {
        if (x.isEmpty()) return 0; List<Double> s = new ArrayList<>(x); Collections.sort(s);
        int n = s.size(); return n % 2 == 1 ? s.get(n / 2) : (s.get(n / 2 - 1) + s.get(n / 2)) / 2;
    }
    /** Sample variance, divide by (n-1). */
    public static double variance(List<Double> x) {
        int n = x.size(); if (n < 2) return 0; double m = mean(x), s = 0;
        for (double v : x) s += (v - m) * (v - m); return s / (n - 1);
    }
    public static double sd(List<Double> x) { return Math.sqrt(variance(x)); }
    /** t critical value, 95% two-tailed. */
    public static double tCrit(int df) {
        int[] d = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 15, 20, 25, 29, 30, 40};
        double[] t = {12.706, 4.303, 3.182, 2.776, 2.571, 2.447, 2.365, 2.306, 2.262, 2.228, 2.131, 2.086, 2.060, 2.045, 2.042, 2.021};
        if (df > 40) return 1.96; double r = t[0];
        for (int i = 0; i < d.length; i++) if (d[i] <= df) r = t[i]; return r;
    }
    /** 95% confidence interval half-width = t * s / sqrt(n). */
    public static double ci95(List<Double> x) { int n = x.size(); return n < 2 ? 0 : tCrit(n - 1) * sd(x) / Math.sqrt(n); }
    /** Percentile (p in 0..100) of a sorted list, linear interpolation at position (n-1)p/100. Q1=P25, Q2=P50, Q3=P75. */
    public static double percentile(List<Double> sorted, double p) {
        int n = sorted.size(); if (n == 0) return 0; double pos = (n - 1) * p / 100.0; int lo = (int) Math.floor(pos), hi = (int) Math.ceil(pos);
        return sorted.get(lo) + (pos - lo) * (sorted.get(hi) - sorted.get(lo));
    }
    /** Karl Pearson r = Sxy / sqrt(Sxx Syy). Returns {r, b, a, n}; NaN when X or Y has no variation. Regression of Y on X: b = Sxy/Sxx, a = ybar - b xbar. */
    public static double[] pearson(List<Double> x, List<Double> y) {
        int n = x.size(); double mx = mean(x), my = mean(y), sxx = 0, syy = 0, sxy = 0;
        for (int i = 0; i < n; i++) { double dx = x.get(i) - mx, dy = y.get(i) - my; sxx += dx * dx; syy += dy * dy; sxy += dx * dy; }
        if (sxx < 1e-12 || syy < 1e-12) return new double[]{Double.NaN, Double.NaN, Double.NaN, n};
        double b = sxy / sxx; return new double[]{sxy / Math.sqrt(sxx * syy), b, my - b * mx, n};
    }
}
