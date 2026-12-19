package com.example.cabdispatch;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CabDispatchWindowTest {

    @Test
    void findsLongestBalancedSubarrayWithIndices() {
        int[] waitTimes = {8, 2, 4, 7};
        CabDispatchWindow.WindowResult result = CabDispatchWindow.findLongestBalancedWindow(waitTimes, 4);
        assertEquals(2, result.length());
        assertEquals(1, result.startIndex());
        assertEquals(2, result.endIndex());

        int[] surge = {10, 1, 2, 4, 7, 2};
        assertEquals(4, CabDispatchWindow.longestBalancedLength(surge, 5));
    }

    @Test
    void handlesDuplicatesAndStrictLimit() {
        int[] flat = {4, 2, 2, 2, 4, 4, 2, 2};
        assertEquals(3, CabDispatchWindow.longestBalancedLength(flat, 0));
        assertEquals(8, CabDispatchWindow.longestBalancedLength(flat, 2));
    }

    @Test
    void handlesEmptySingleAndInvalidLimit() {
        CabDispatchWindow.WindowResult empty = CabDispatchWindow.findLongestBalancedWindow(new int[0], 5);
        assertTrue(empty.isEmpty());
        assertEquals(1, CabDispatchWindow.longestBalancedLength(new int[]{42}, 0));
        assertThrows(IllegalArgumentException.class, () -> CabDispatchWindow.longestBalancedLength(new int[]{1, 2}, -1));
    }
}
