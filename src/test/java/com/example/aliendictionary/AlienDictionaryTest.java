package com.example.aliendictionary;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AlienDictionaryTest {

    @Test
    void derivesValidOrderFromStandardExample() {
        String[] words = {"wrt", "wrf", "er", "ett", "rftt"};
        assertEquals("wertf", AlienDictionary.deriveOrder(words));
    }

    @Test
    void handlesSingleWordAndDeterministicTieBreaking() {
        assertEquals("a", AlienDictionary.deriveOrder(new String[]{"a"}));
        assertEquals("zx", AlienDictionary.deriveOrder(new String[]{"z", "x"}));
        // Unrelated characters break ties lexicographically via min-heap
        assertEquals("abcd", AlienDictionary.deriveOrder(new String[]{"ab", "cd"}));
    }

    @Test
    void returnsEmptyOnCycleOrInvalidPrefixOrder() {
        // Cycle: z -> x -> z
        assertEquals("", AlienDictionary.deriveOrder(new String[]{"z", "x", "z"}));
        // Invalid prefix: "abc" before "ab"
        assertEquals("", AlienDictionary.deriveOrder(new String[]{"abc", "ab"}));
    }

    @Test
    void rejectsNullInput() {
        assertThrows(NullPointerException.class, () -> AlienDictionary.deriveOrder(null));
    }
}
