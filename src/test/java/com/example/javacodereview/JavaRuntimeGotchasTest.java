package com.example.javacodereview;

import org.junit.jupiter.api.Test;

import java.util.ConcurrentModificationException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JavaRuntimeGotchasTest {

    @Test
    void demonstratesIntegerCacheAndStringPool() {
        assertTrue(JavaRuntimeGotchas.integerCacheTrap(127));
        assertFalse(JavaRuntimeGotchas.integerCacheTrap(128));
        assertFalse(JavaRuntimeGotchas.stringLiteralEqualsNewString());
    }

    @Test
    void demonstratesFinallyOverrideAndMutableMapKey() {
        assertEquals("from-finally", JavaRuntimeGotchas.finallyOverridesReturn());
        assertNull(JavaRuntimeGotchas.mutableMapKeyGetsLost());
    }

    @Test
    void demonstratesFixedListAndFailFastIterator() {
        assertThrows(UnsupportedOperationException.class, JavaRuntimeGotchas::arraysAsListAddThrows);
        assertThrows(ConcurrentModificationException.class, JavaRuntimeGotchas::forEachRemoveThrows);
        assertEquals(List.of("a", "c"), JavaRuntimeGotchas.safeIteratorRemove());
    }
}
