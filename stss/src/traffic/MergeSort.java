package traffic;

/** ADA: Merge sort (divide and conquer). T(n) = 2T(n/2) + n  =>  O(n log n). Counts comparisons. */
public class MergeSort {
    public static long comparisons;

    /** Returns indices of 'keys' ordered from largest to smallest value. */
    public static int[] sortDesc(double[] keys) {
        comparisons = 0;
        int[] idx = new int[keys.length];
        for (int i = 0; i < idx.length; i++) idx[i] = i;
        sort(idx, 0, idx.length - 1, keys, new int[idx.length]);
        return idx;
    }

    private static void sort(int[] a, int lo, int hi, double[] k, int[] tmp) {
        if (lo >= hi) return;
        int mid = (lo + hi) / 2;
        sort(a, lo, mid, k, tmp);          // divide
        sort(a, mid + 1, hi, k, tmp);
        int i = lo, j = mid + 1, t = lo;   // combine (merge)
        while (i <= mid && j <= hi) {
            comparisons++;
            if (k[a[i]] >= k[a[j]]) tmp[t++] = a[i++]; else tmp[t++] = a[j++];
        }
        while (i <= mid) tmp[t++] = a[i++];
        while (j <= hi) tmp[t++] = a[j++];
        for (t = lo; t <= hi; t++) a[t] = tmp[t];
    }

    /** Bubble sort comparison count, only used to compare growth O(n^2) against merge sort. */
    public static long bubbleComparisons(double[] src) {
        double[] a = src.clone(); long c = 0;
        for (int i = 0; i < a.length - 1; i++)
            for (int j = 0; j < a.length - 1 - i; j++) { c++; if (a[j] < a[j + 1]) { double t = a[j]; a[j] = a[j + 1]; a[j + 1] = t; } }
        return c;
    }
}
