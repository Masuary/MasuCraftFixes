package com.masuary.masucraftfixes.mixin;

import com.masuary.masucraftfixes.spawning.NaturalSpawnerOptimization;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.StructureFeatureManager;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = NaturalSpawner.class, priority = 1100)
public abstract class NaturalSpawnerMixin {

    @Inject(method = "spawnForChunk", at = @At("HEAD"), cancellable = true)
    private static void masucraftfixes$skipEmptyChunk(
            ServerLevel level,
            LevelChunk chunk,
            NaturalSpawner.SpawnState spawnState,
            boolean spawnFriendlies,
            boolean spawnMonsters,
            boolean forcedDespawn,
            CallbackInfo ci) {
        if (NaturalSpawnerOptimization.isChunkEmpty(chunk)) {
            NaturalSpawnerOptimization.recordSkippedEmptyChunk();
            ci.cancel();
        }
    }

    @Inject(
            method = "spawnCategoryForPosition(Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V",
            at = @At("HEAD"),
            cancellable = true)
    private static void masucraftfixes$skipEmptyOverworldAirBand(
            MobCategory category,
            ServerLevel level,
            ChunkAccess chunk,
            BlockPos pos,
            NaturalSpawner.SpawnPredicate predicate,
            NaturalSpawner.AfterSpawnCallback afterSpawn,
            CallbackInfo ci) {
        if (NaturalSpawnerOptimization.isEmptyOverworldAirBand(category, level, chunk, pos)) {
            NaturalSpawnerOptimization.recordSkippedEmptyAirBand();
            ci.cancel();
        }
    }

    @Inject(
            method = "isValidSpawnPostitionForType",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/NaturalSpawner;canSpawnMobAt(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/StructureFeatureManager;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/world/level/biome/MobSpawnSettings$SpawnerData;Lnet/minecraft/core/BlockPos;)Z"),
            cancellable = true)
    private static void masucraftfixes$checkPlacementBeforeBiomeLookup(
            ServerLevel level,
            MobCategory category,
            StructureFeatureManager structureFeatureManager,
            ChunkGenerator chunkGenerator,
            MobSpawnSettings.SpawnerData spawnerData,
            BlockPos.MutableBlockPos pos,
            double distanceSqr,
            CallbackInfoReturnable<Boolean> cir) {
        EntityType<?> entityType = spawnerData.type;
        SpawnPlacements.Type placementType = SpawnPlacements.getPlacementType(entityType);
        if (!NaturalSpawner.isSpawnPositionOk(placementType, level, pos, entityType)) {
            NaturalSpawnerOptimization.recordSkippedBiomeLookup();
            cir.setReturnValue(false);
        }
    }
}
