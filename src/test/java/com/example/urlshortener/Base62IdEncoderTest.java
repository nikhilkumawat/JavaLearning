package com.example.urlshortener;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class Base62IdEncoderTest {

    @Test
    void base62RoundTripsIdsCleanly() {
        assertEquals("0", Base62IdEncoder.encodeBase62(0));
        assertEquals(0, Base62IdEncoder.decodeBase62("0"));

        long sample = 9_876_543_210_123L;
        String code = Base62IdEncoder.encodeBase62(sample);
        assertEquals(sample, Base62IdEncoder.decodeBase62(code));
        assertThrows(IllegalArgumentException.class, () -> Base62IdEncoder.decodeBase62("bad!"));
    }

    @Test
    void snowflakeGeneratesUniqueIdsAcrossRegions() {
        Base62IdEncoder.SnowflakeIdGenerator usEast = new Base62IdEncoder.SnowflakeIdGenerator(1, 3);
        Base62IdEncoder.SnowflakeIdGenerator euWest = new Base62IdEncoder.SnowflakeIdGenerator(2, 3);

        Set<Long> seen = new HashSet<>();
        for (int i = 0; i < 500; i++) {
            long id1 = usEast.nextId();
            long id2 = euWest.nextId();
            assertEquals(1, Base62IdEncoder.SnowflakeIdGenerator.extractRegionId(id1));
            assertEquals(2, Base62IdEncoder.SnowflakeIdGenerator.extractRegionId(id2));
            assertTrue(seen.add(id1));
            assertTrue(seen.add(id2));
        }
        assertEquals(1000, seen.size());
    }
}
