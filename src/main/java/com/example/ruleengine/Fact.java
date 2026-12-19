package com.example.ruleengine;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable input context evaluated by business rules.
 */
public final class Fact {

    private final Map<String, Object> attributes;

    public Fact(Map<String, Object> attributes) {
        Objects.requireNonNull(attributes, "attributes must not be null");
        this.attributes = Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
    }

    public Object get(String key) {
        return attributes.get(key);
    }

    @SuppressWarnings("unchecked")
    public <T> T get(String key, Class<T> type) {
        Object value = attributes.get(key);
        if (value == null) {
            return null;
        }
        if (!type.isInstance(value)) {
            throw new ClassCastException(
                    "Attribute '" + key + "' is " + value.getClass().getSimpleName()
                            + ", expected " + type.getSimpleName());
        }
        return (T) value;
    }

    public Map<String, Object> asMap() {
        return attributes;
    }
}
