package com.example.streamingmedian;

import java.util.Comparator;
import java.util.PriorityQueue;

/**
 * Computes the exact running median of a number stream using two balanced heaps.
 * <ul>
 *   <li>{@link #add(double)}: {@code O(log n)} time</li>
 *   <li>{@link #getMedian()}: {@code O(1)} time</li>
 *   <li>Space: {@code O(n)}</li>
 * </ul>
 */
public class ExactStreamingMedian {

    // Lower half: largest element on top
    private final PriorityQueue<Double> maxHeap = new PriorityQueue<>(Comparator.reverseOrder());
    // Upper half: smallest element on top
    private final PriorityQueue<Double> minHeap = new PriorityQueue<>();

    public void add(double value) {
        if (Double.isNaN(value)) {
            throw new IllegalArgumentException("NaN is not supported");
        }
        if (maxHeap.isEmpty() || value <= maxHeap.peek()) {
            maxHeap.offer(value);
        } else {
            minHeap.offer(value);
        }
        rebalance();
    }

    public double getMedian() {
        if (maxHeap.isEmpty()) {
            throw new IllegalStateException("No elements added yet");
        }
        if (maxHeap.size() > minHeap.size()) {
            return maxHeap.peek();
        }
        return (maxHeap.peek() + minHeap.peek()) / 2.0;
    }

    public int count() {
        return maxHeap.size() + minHeap.size();
    }

    private void rebalance() {
        if (maxHeap.size() > minHeap.size() + 1) {
            minHeap.offer(maxHeap.poll());
        } else if (minHeap.size() > maxHeap.size()) {
            maxHeap.offer(minHeap.poll());
        }
    }
}
