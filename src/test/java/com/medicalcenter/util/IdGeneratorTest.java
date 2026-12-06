package com.medicalcenter.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IdGeneratorTest {

    @Test
    void next_countsPerPrefix() {
        IdGenerator ids = new IdGenerator();

        assertEquals("PAT-0001", ids.next("PAT", 4));
        assertEquals("PAT-0002", ids.next("PAT", 4));
        assertEquals("DEN-001", ids.next("DEN", 3));
    }

    @Test
    void remember_continuesAfterLoadedIds() {
        IdGenerator ids = new IdGenerator();
        ids.remember("PAT-0003");
        ids.remember("PAT-0001");

        assertEquals("PAT-0004", ids.next("PAT", 4));
    }

    @Test
    void remember_ignoresValuesThatAreNotGeneratedIds() {
        IdGenerator ids = new IdGenerator();
        ids.remember("drbrown");
        ids.remember("PAT-");
        ids.remember(null);

        assertEquals("PAT-0001", ids.next("PAT", 4));
    }
}
