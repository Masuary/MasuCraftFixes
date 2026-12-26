package com.masuary.masucraftfixes.mixin;

import com.masuary.masucraftfixes.vault.FinishedVaultCleanup;
import iskallia.vault.core.vault.Vault;
import iskallia.vault.world.data.ServerVaults;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ServerVaults.class, remap = false)
public class ServerVaultsMixin {

    @Inject(method = "removeVault", at = @At("TAIL"))
    private void ensureFinishedVaultReleased(Vault vault, CallbackInfoReturnable<Boolean> cir) {
        if (vault != null && cir.getReturnValueZ() && vault.has(Vault.FINISHED)) {
            FinishedVaultCleanup.releaseAndMarkWorldForDeletion(vault);
        }
    }
}
