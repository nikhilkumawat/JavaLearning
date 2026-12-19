package com.example.urlshortener;

/**
 * Distributed Snowflake-style 64-bit ID generator with Base62 encoder/decoder.
 *
 * <p>Bit layout (total 63 positive bits):
 * <ul>
 *   <li>41 bits: timestamp delta in milliseconds since custom epoch (~69 years)</li>
 *   <li>5 bits: region / datacenter ID (0..31 — prevents cross-region ID collisions!)</li>
 *   <li>5 bits: worker / machine ID (0..31 per region)</li>
 *   <li>12 bits: per-millisecond sequence (0..4095 IDs/ms per worker)</li>
 * </ul>
 */
public final class Base62IdEncoder {

    private static final String ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final int BASE = ALPHABET.length();

    private static final long CUSTOM_EPOCH_MS = 1_704_067_200_000L; // 2024-01-01T00:00:00Z
    private static final int SEQUENCE_BITS = 12;
    private static final int WORKER_BITS = 5;
    private static final int REGION_BITS = 5;

    private static final long MAX_SEQUENCE = (1L << SEQUENCE_BITS) - 1;
    private static final long MAX_WORKER_ID = (1L << WORKER_BITS) - 1;
    private static final long MAX_REGION_ID = (1L << REGION_BITS) - 1;

    private static final int WORKER_SHIFT = SEQUENCE_BITS;
    private static final int REGION_SHIFT = SEQUENCE_BITS + WORKER_BITS;
    private static final int TIMESTAMP_SHIFT = SEQUENCE_BITS + WORKER_BITS + REGION_BITS;

    public static final class SnowflakeIdGenerator {
        private final long regionId;
        private final long workerId;
        private long lastTimestamp = -1L;
        private long sequence;

        public SnowflakeIdGenerator(long regionId, long workerId) {
            if (regionId < 0 || regionId > MAX_REGION_ID) {
                throw new IllegalArgumentException("regionId must be in [0, " + MAX_REGION_ID + "]");
            }
            if (workerId < 0 || workerId > MAX_WORKER_ID) {
                throw new IllegalArgumentException("workerId must be in [0, " + MAX_WORKER_ID + "]");
            }
            this.regionId = regionId;
            this.workerId = workerId;
        }

        public synchronized long nextId() {
            long now = System.currentTimeMillis();
            if (now < lastTimestamp) {
                throw new IllegalStateException("Clock moved backwards by " + (lastTimestamp - now) + " ms");
            }
            if (now == lastTimestamp) {
                sequence = (sequence + 1) & MAX_SEQUENCE;
                if (sequence == 0) {
                    while ((now = System.currentTimeMillis()) <= lastTimestamp) {
                        // wait for next millisecond
                    }
                }
            } else {
                sequence = 0L;
            }
            lastTimestamp = now;
            return ((now - CUSTOM_EPOCH_MS) << TIMESTAMP_SHIFT)
                    | (regionId << REGION_SHIFT)
                    | (workerId << WORKER_SHIFT)
                    | sequence;
        }

        public static long extractRegionId(long id) {
            return (id >> REGION_SHIFT) & MAX_REGION_ID;
        }
    }

    private Base62IdEncoder() {
    }

    public static String encodeBase62(long id) {
        if (id < 0) {
            throw new IllegalArgumentException("id must be non-negative, got: " + id);
        }
        if (id == 0) {
            return "0";
        }
        StringBuilder sb = new StringBuilder();
        long value = id;
        while (value > 0) {
            sb.append(ALPHABET.charAt((int) (value % BASE)));
            value /= BASE;
        }
        return sb.reverse().toString();
    }

    public static long decodeBase62(String code) {
        if (code == null || code.isEmpty()) {
            throw new IllegalArgumentException("code must not be null or empty");
        }
        long result = 0L;
        for (int i = 0; i < code.length(); i++) {
            int digit = ALPHABET.indexOf(code.charAt(i));
            if (digit < 0) {
                throw new IllegalArgumentException("Invalid Base62 character: " + code.charAt(i));
            }
            result = result * BASE + digit;
        }
        return result;
    }
}
