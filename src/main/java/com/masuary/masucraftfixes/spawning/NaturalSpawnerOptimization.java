package com.masuary.masucraftfixes.spawning;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraftforge.fml.ModList;

import java.util.concurrent.atomic.LongAdder;

/**
 * Skips redundant NaturalSpawner work on empty skyblock chunks and empty Overworld section bands,
 * and checks cheap block placement before expensive biome/structure lookups.
 */
public final class NaturalSpawnerOptimization {

    private static final boolean ALEXS_MOBS_LOADED = detectAlexsMobs();

    private static final LongAdder SKIPPED_EMPTY_CHUNKS = new LongAdder();
    private static final LongAdder SKIPPED_EMPTY_AIR_BANDS = new LongAdder();
    private static final LongAdder SKIPPED_BIOME_LOOKUPS = new LongAdder();

    private NaturalSpawnerOptimization() {
    }

    private static boolean detectAlexsMobs() {
        ModList modList = ModList.get();
        return modList != null && modList.isLoaded("alexsmobs");
    }

    public static boolean isChunkEmpty(ChunkAccess chunk) {
        for (LevelChunkSection section : chunk.getSections()) {
            if (section != null && !section.hasOnlyAir()) {
                return false;
            }
        }
        return true;
    }

    static boolean shouldSkipOverworldAirBand(boolean isOverworld, boolean isCreature, boolean alexsMobsLoaded) {
        return isOverworld && !(isCreature && alexsMobsLoaded);
    }

    static int sectionIndexOrOutOfBounds(int y, int minBuildHeight, int maxBuildHeight, int sectionCount) {
        if (y < minBuildHeight || y >= maxBuildHeight) {
            return -1;
        }
        int sectionIndex = (y >> 4) - (minBuildHeight >> 4);
        if (sectionIndex < 0 || sectionIndex >= sectionCount) {
            return -1;
        }
        return sectionIndex;
    }

    public static boolean isEmptyOverworldAirBand(
            MobCategory category, ServerLevel level, ChunkAccess originChunk, BlockPos pos) {
        if (!shouldSkipOverworldAirBand(
                Level.OVERWORLD.equals(level.dimension()), category == MobCategory.CREATURE, ALEXS_MOBS_LOADED)) {
            return false;
        }
        int y = pos.getY();
        if (!isBandEmptyInChunk(originChunk, y)) {
            return false;
        }
        ServerChunkCache chunkSource = level.getChunkSource();
        int originX = originChunk.getPos().x;
        int originZ = originChunk.getPos().z;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                LevelChunk neighbor = chunkSource.getChunkNow(originX + dx, originZ + dz);
                if (neighbor == null || !isBandEmptyInChunk(neighbor, y)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean isBandEmptyInChunk(ChunkAccess chunk, int y) {
        int minBuildHeight = chunk.getMinBuildHeight();
        int maxBuildHeight = chunk.getMaxBuildHeight();
        int sectionCount = chunk.getSectionsCount();
        int atIndex = sectionIndexOrOutOfBounds(y, minBuildHeight, maxBuildHeight, sectionCount);
        if (!isSectionAir(chunk, atIndex)) {
            return false;
        }
        int belowIndex = sectionIndexOrOutOfBounds(y - 1, minBuildHeight, maxBuildHeight, sectionCount);
        return belowIndex == atIndex || isSectionAir(chunk, belowIndex);
    }

    private static boolean isSectionAir(ChunkAccess chunk, int sectionIndex) {
        if (sectionIndex < 0) {
            return true;
        }
        LevelChunkSection section = chunk.getSection(sectionIndex);
        return section == null || section.hasOnlyAir();
    }

    public static void recordSkippedEmptyChunk() {
        SKIPPED_EMPTY_CHUNKS.increment();
    }

    public static void recordSkippedEmptyAirBand() {
        SKIPPED_EMPTY_AIR_BANDS.increment();
    }

    public static void recordSkippedBiomeLookup() {
        SKIPPED_BIOME_LOOKUPS.increment();
    }

    public static long skippedEmptyChunksSinceStart() {
        return SKIPPED_EMPTY_CHUNKS.sum();
    }

    public static long skippedEmptyAirBandsSinceStart() {
        return SKIPPED_EMPTY_AIR_BANDS.sum();
    }

    public static long skippedBiomeLookupsSinceStart() {
        return SKIPPED_BIOME_LOOKUPS.sum();
    }

    static void resetCountersForTests() {
        SKIPPED_EMPTY_CHUNKS.reset();
        SKIPPED_EMPTY_AIR_BANDS.reset();
        SKIPPED_BIOME_LOOKUPS.reset();
    }

    public static String statusSummary() {
        return "NaturalSpawner skips since start: emptyChunks=" + skippedEmptyChunksSinceStart()
                + ", emptyOverworldAirBands=" + skippedEmptyAirBandsSinceStart()
                + ", preBiomePlacement=" + skippedBiomeLookupsSinceStart();
    }
}
