package com.masuary.masucraftfixes.mixin;

import iskallia.vault.gear.drip.DripSpark;
import iskallia.vault.util.MiscUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Keeps {@code vaultAnnounceUnlocks = false} (avoiding per-unlock chat spam) while broadcasting Greed Drip tier
 * upgrades to all players via {@link MiscUtils#broadcast(Component)}, so ProxyMod relays them across backends.
 */
@Mixin(value = DripSpark.class, remap = false)
public class DripSparkMixin {

    @Redirect(
            method = "announceInChat",
            at = @At(
                    value = "INVOKE",
                    target = "Liskallia/vault/unlock/UnlockAnnouncer;announceNow(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/chat/Component;)V"
            )
    )
    private static void broadcastDripAnnouncement(ServerPlayer player, Component message) {
        if (message != null) {
            MiscUtils.broadcast(message);
        }
    }
}
