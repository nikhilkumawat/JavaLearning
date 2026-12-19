package com.example.streamingmedian;

import java.util.Arrays;

/**
 * Computes an approximate running median in strict <strong>O(1) time and O(1) space</strong>
 * using the <strong>P² (Jain &amp; Chlamtac)</strong> 5-marker algorithm.
 *
 * <p>Only 5 marker heights ({@code q}), integer positions ({@code n}), desired positions
 * ({@code np}), and increments ({@code dn}) are stored—zero unbounded history.
 * Markers estimate the 0th, 25th, 50th (median), 75th, and 100th percentiles.
 */
public class ApproximateStreamingMedian {

    private final double[] q = new double[5];  // marker heights
    private final int[] n = new int[5];        // actual marker positions (1-based)
    private final double[] np = new double[5]; // desired marker positions
    private final double[] dn = {0.0, 0.25, 0.5, 0.75, 1.0};
    private long count;

    public void add(double x) {
        if (Double.isNaN(x)) {
            throw new IllegalArgumentException("NaN is not supported");
        }

        if (count < 5) {
            q[(int) count] = x;
            count++;
            if (count == 5) {
                Arrays.sort(q);
                for (int i = 0; i < 5; i++) {
                    n[i] = i + 1;
                    np[i] = i + 1;
                }
            }
            return;
        }

        count++;
        int k;
        if (x < q[0]) {
            q[0] = x;
            k = 0;
        } else if (x < q[1]) {
            k = 0;
        } else if (x < q[2]) {
            k = 1;
        } else if (x < q[3]) {
            k = 2;
        } else if (x <= q[4]) {
            k = 3;
        } else {
            q[4] = x;
            k = 3;
        }

        for (int i = k + 1; i < 5; i++) {
            n[i]++;
        }
        for (int i = 0; i < 5; i++) {
            np[i] += dn[i];
        }

        for (int i = 1; i <= 3; i++) {
            double d = np[i] - n[i];
            if ((d >= 1.0 && n[i + 1] - n[i] > 1) || (d <= -1.0 && n[i - 1] - n[i] < -1)) {
                int sign = d >= 0 ? 1 : -1;
                double qPrime = parabolic(i, sign);
                if (q[i - 1] < qPrime && qPrime < q[i + 1]) {
                    q[i] = qPrime;
                } else {
                    q[i] = linear(i, sign);
                }
                n[i] += sign;
            }
        }
    }

    public double getMedian() {
        if (count == 0) {
            throw new IllegalStateException("No elements added yet");
        }
        if (count < 5) {
            double[] copy = Arrays.copyOf(q, (int) count);
            Arrays.sort(copy);
            int mid = copy.length / 2;
            return (copy.length % 2 == 1) ? copy[mid] : (copy[mid - 1] + copy[mid]) / 2.0;
        }
        return q[2];
    }

    public long count() {
        return count;
    }

    private double parabolic(int i, int d) {
        double term1 = (n[i] - n[i - 1] + d) * (q[i + 1] - q[i]) / (n[i + 1] - n[i]);
        double term2 = (n[i + 1] - n[i] - d) * (q[i] - q[i - 1]) / (n[i] - n[i - 1]);
        return q[i] + ((double) d / (n[i + 1] - n[i - 1])) * (term1 + term2);
    }

    private double linear(int i, int d) {
        return q[i] + d * (q[i + d] - q[i]) / (n[i + d] - n[i]);
    }
}
