package com.masuary.masucraftfixes.mixin;

import com.masuary.masucraftfixes.vault.RoomShareGuard;
import iskallia.vault.core.vault.Vault;
import iskallia.vault.core.vault.stat.StatCollector;
import iskallia.vault.core.world.storage.VirtualWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

@Mixin(value = StatCollector.class, remap = false)
public class StatCollectorMixin {

    @Inject(method = "triggerShareEvent", at = @At("HEAD"), cancellable = true)
    private void skipShareEventForMissingListener(
            Vault vault,
            VirtualWorld world,
            ResourceLocation id,
            UUID playerId,
            BlockPos pos,
            CallbackInfo ci) {
        if (RoomShareGuard.shouldSkipShareEvent(vault, playerId)) {
            ci.cancel();
        }
    }
}
