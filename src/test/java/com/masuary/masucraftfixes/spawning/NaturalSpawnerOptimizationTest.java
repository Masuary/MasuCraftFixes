package com.masuary.masucraftfixes.spawning;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NaturalSpawnerOptimizationTest {

    @BeforeEach
    void resetCounters() {
        NaturalSpawnerOptimization.resetCountersForTests();
    }

    @Test
    void shouldSkipOverworldAirBandRespectsDimensionAndAlexsMobsCreatureGuard() {
        assertTrue(NaturalSpawnerOptimization.shouldSkipOverworldAirBand(true, false, false));
        assertTrue(NaturalSpawnerOptimization.shouldSkipOverworldAirBand(true, false, true));
        assertTrue(NaturalSpawnerOptimization.shouldSkipOverworldAirBand(true, true, false));
        assertFalse(NaturalSpawnerOptimization.shouldSkipOverworldAirBand(true, true, true));

        assertFalse(NaturalSpawnerOptimization.shouldSkipOverworldAirBand(false, false, false));
        assertFalse(NaturalSpawnerOptimization.shouldSkipOverworldAirBand(false, false, true));
        assertFalse(NaturalSpawnerOptimization.shouldSkipOverworldAirBand(false, true, false));
        assertFalse(NaturalSpawnerOptimization.shouldSkipOverworldAirBand(false, true, true));
    }

    @Test
    void sectionIndexOrOutOfBoundsHandlesOverworldBoundsAndSectionBoundaries() {
        assertEquals(-1, NaturalSpawnerOptimization.sectionIndexOrOutOfBounds(-65, -64, 320, 24));
        assertEquals(0, NaturalSpawnerOptimization.sectionIndexOrOutOfBounds(-64, -64, 320, 24));
        assertEquals(0, NaturalSpawnerOptimization.sectionIndexOrOutOfBounds(-49, -64, 320, 24));
        assertEquals(1, NaturalSpawnerOptimization.sectionIndexOrOutOfBounds(-48, -64, 320, 24));
        assertEquals(4, NaturalSpawnerOptimization.sectionIndexOrOutOfBounds(0, -64, 320, 24));
        assertEquals(7, NaturalSpawnerOptimization.sectionIndexOrOutOfBounds(63, -64, 320, 24));
        assertEquals(8, NaturalSpawnerOptimization.sectionIndexOrOutOfBounds(64, -64, 320, 24));
        assertEquals(8, NaturalSpawnerOptimization.sectionIndexOrOutOfBounds(79, -64, 320, 24));
        assertEquals(9, NaturalSpawnerOptimization.sectionIndexOrOutOfBounds(80, -64, 320, 24));
        assertEquals(23, NaturalSpawnerOptimization.sectionIndexOrOutOfBounds(319, -64, 320, 24));
        assertEquals(-1, NaturalSpawnerOptimization.sectionIndexOrOutOfBounds(320, -64, 320, 24));

        assertEquals(-1, NaturalSpawnerOptimization.sectionIndexOrOutOfBounds(-1, 0, 256, 16));
        assertEquals(0, NaturalSpawnerOptimization.sectionIndexOrOutOfBounds(0, 0, 256, 16));
        assertEquals(15, NaturalSpawnerOptimization.sectionIndexOrOutOfBounds(255, 0, 256, 16));
        assertEquals(-1, NaturalSpawnerOptimization.sectionIndexOrOutOfBounds(256, 0, 256, 16));

        assertEquals(-1, NaturalSpawnerOptimization.sectionIndexOrOutOfBounds(16, 0, 256, 1));
    }

    @Test
    void countersAndStatusSummaryTrackAllThreeSkipPaths() {
        NaturalSpawnerOptimization.recordSkippedEmptyChunk();
        NaturalSpawnerOptimization.recordSkippedEmptyChunk();
        NaturalSpawnerOptimization.recordSkippedEmptyAirBand();
        NaturalSpawnerOptimization.recordSkippedBiomeLookup();
        NaturalSpawnerOptimization.recordSkippedBiomeLookup();
        NaturalSpawnerOptimization.recordSkippedBiomeLookup();

        assertEquals(2L, NaturalSpawnerOptimization.skippedEmptyChunksSinceStart());
        assertEquals(1L, NaturalSpawnerOptimization.skippedEmptyAirBandsSinceStart());
        assertEquals(3L, NaturalSpawnerOptimization.skippedBiomeLookupsSinceStart());
        assertEquals(
                "NaturalSpawner skips since start: emptyChunks=2, emptyOverworldAirBands=1, preBiomePlacement=3",
                NaturalSpawnerOptimization.statusSummary());
    }
}
