package com.example.javacodereview;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.ConcurrentModificationException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Executable examples of common Java code-review questions where interviewers
 * ask you to predict the exact runtime behavior and explain why.
 */
public final class JavaRuntimeGotchas {

    private JavaRuntimeGotchas() {
    }

    /**
     * {@code Integer} caches boxed values in {@code [-128, 127]}.
     * Comparing boxed wrappers with {@code ==} checks reference identity, not value equality.
     */
    public static boolean integerCacheTrap(int value) {
        Integer a = value;
        Integer b = value;
        return a == b;
    }

    /**
     * A {@code return} inside {@code finally} silently overrides the {@code return}
     * (or even an exception!) from the {@code try} block.
     */
    @SuppressWarnings("finally")
    public static String finallyOverridesReturn() {
        try {
            return "from-try";
        } finally {
            return "from-finally";
        }
    }

    /**
     * String literals share the string pool, while {@code new String(...)} allocates a new object.
     */
    public static boolean stringLiteralEqualsNewString() {
        String literal = "hello";
        String heapObj = new String("hello");
        return literal == heapObj;
    }

    /**
     * Mutating a field used in {@code hashCode()} after inserting into a {@link HashMap}
     * leaves the entry stuck in the old bucket, so {@code get()} returns {@code null}.
     */
    public static final class MutableKey {
        public String id;

        public MutableKey(String id) {
            this.id = id;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof MutableKey other)) {
                return false;
            }
            return Objects.equals(id, other.id);
        }

        @Override
        public int hashCode() {
            return Objects.hash(id);
        }
    }

    public static String mutableMapKeyGetsLost() {
        Map<MutableKey, String> map = new HashMap<>();
        MutableKey key = new MutableKey("A");
        map.put(key, "value");
        key.id = "B"; // breaks bucket lookup
        return map.get(key); // null!
    }

    /**
     * {@link Arrays#asList(Object[])} returns a fixed-size list backed by the array.
     * Calling {@code add()} or {@code remove()} throws {@link UnsupportedOperationException}.
     */
    public static void arraysAsListAddThrows() {
        List<String> fixed = Arrays.asList("a", "b");
        fixed.add("c");
    }

    /**
     * Removing from an {@link ArrayList} inside a for-each loop triggers
     * {@link ConcurrentModificationException} (fail-fast iterator).
     */
    public static void forEachRemoveThrows() {
        List<String> list = new ArrayList<>(List.of("a", "b", "c"));
        for (String s : list) {
            if ("a".equals(s)) {
                list.remove(s);
            }
        }
    }

    /**
     * Safe removal using {@link Iterator#remove()}.
     */
    public static List<String> safeIteratorRemove() {
        List<String> list = new ArrayList<>(List.of("a", "b", "c"));
        Iterator<String> it = list.iterator();
        while (it.hasNext()) {
            if ("b".equals(it.next())) {
                it.remove();
            }
        }
        return list;
    }
}
