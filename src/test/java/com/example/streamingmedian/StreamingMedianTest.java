package com.example.streamingmedian;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class StreamingMedianTest {

    @Test
    void exactStreamingMedianHandlesOddEvenAndNegatives() {
        ExactStreamingMedian median = new ExactStreamingMedian();
        assertThrows(IllegalStateException.class, median::getMedian);

        median.add(5);
        assertEquals(5.0, median.getMedian());

        median.add(15);
        assertEquals(10.0, median.getMedian());

        median.add(1);
        assertEquals(5.0, median.getMedian());

        median.add(3);
        assertEquals(4.0, median.getMedian());

        median.add(-10);
        assertEquals(3.0, median.getMedian());
        assertEquals(5, median.count());
    }

    @Test
    void approximateMedianMatchesSmallPrefixExactly() {
        ApproximateStreamingMedian approx = new ApproximateStreamingMedian();
        assertThrows(IllegalStateException.class, approx::getMedian);

        approx.add(10);
        assertEquals(10.0, approx.getMedian());
        approx.add(20);
        assertEquals(15.0, approx.getMedian());
        approx.add(5);
        assertEquals(10.0, approx.getMedian());
        approx.add(30);
        assertEquals(15.0, approx.getMedian());
    }

    @Test
    void approximateP2TracksExactMedianInConstantSpace() {
        ExactStreamingMedian exact = new ExactStreamingMedian();
        ApproximateStreamingMedian approx = new ApproximateStreamingMedian();
        Random rng = new Random(42);

        for (int i = 0; i < 10_000; i++) {
            double val = rng.nextDouble() * 1000.0;
            exact.add(val);
            approx.add(val);
        }

        assertEquals(10_000, approx.count());
        double exactVal = exact.getMedian();
        double approxVal = approx.getMedian();
        assertTrue(Math.abs(exactVal - approxVal) < 25.0,
                "Expected approx (" + approxVal + ") close to exact (" + exactVal + ")");
    }
}
