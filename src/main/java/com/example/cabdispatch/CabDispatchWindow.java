package com.example.cabdispatch;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;

/**
 * Finds the longest contiguous subarray where {@code max - min <= maxSpread} in {@code O(n)} time.
 *
 * <p>Framed around cab dispatch SLA monitoring: given wait times (or surge metrics) for
 * consecutive requests, find the longest stable window whose variance stays within {@code maxSpread}.
 */
public final class CabDispatchWindow {

    public record WindowResult(int startIndex, int endIndex, int length) {
        public boolean isEmpty() {
            return length == 0;
        }
    }

    private CabDispatchWindow() {
    }

    public static int longestBalancedLength(int[] metrics, int maxSpread) {
        return findLongestBalancedWindow(metrics, maxSpread).length();
    }

    public static WindowResult findLongestBalancedWindow(int[] metrics, int maxSpread) {
        Objects.requireNonNull(metrics, "metrics must not be null");
        if (maxSpread < 0) {
            throw new IllegalArgumentException("maxSpread must be non-negative, got: " + maxSpread);
        }
        if (metrics.length == 0) {
            return new WindowResult(-1, -1, 0);
        }

        // Store indices so duplicate values are evicted accurately.
        Deque<Integer> maxDeque = new ArrayDeque<>(); // decreasing values
        Deque<Integer> minDeque = new ArrayDeque<>(); // increasing values

        int left = 0;
        int bestStart = 0;
        int bestEnd = 0;
        int bestLen = 1;

        for (int right = 0; right < metrics.length; right++) {
            int val = metrics[right];

            while (!maxDeque.isEmpty() && metrics[maxDeque.peekLast()] <= val) {
                maxDeque.pollLast();
            }
            maxDeque.offerLast(right);

            while (!minDeque.isEmpty() && metrics[minDeque.peekLast()] >= val) {
                minDeque.pollLast();
            }
            minDeque.offerLast(right);

            while ((long) metrics[maxDeque.peekFirst()] - metrics[minDeque.peekFirst()] > maxSpread) {
                if (maxDeque.peekFirst() == left) {
                    maxDeque.pollFirst();
                }
                if (minDeque.peekFirst() == left) {
                    minDeque.pollFirst();
                }
                left++;
            }

            int windowLen = right - left + 1;
            if (windowLen > bestLen) {
                bestLen = windowLen;
                bestStart = left;
                bestEnd = right;
            }
        }

        return new WindowResult(bestStart, bestEnd, bestLen);
    }
}
