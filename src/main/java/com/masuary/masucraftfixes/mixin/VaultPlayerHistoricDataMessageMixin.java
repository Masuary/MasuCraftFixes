package com.masuary.masucraftfixes.mixin;

import com.masuary.masucraftfixes.vault.HistoricDataPacketCap;
import iskallia.vault.core.vault.stat.VaultSnapshot;
import iskallia.vault.network.message.VaultPlayerHistoricDataMessage;
import net.minecraft.network.FriendlyByteBuf;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(value = VaultPlayerHistoricDataMessage.S2C.class, remap = false)
public abstract class VaultPlayerHistoricDataMessageMixin {

    @Shadow
    @Final
    private List<VaultSnapshot> snapshots;

    @Inject(
            method = "encode",
            at = @At(
                    value = "INVOKE",
                    target = "Liskallia/vault/network/message/VaultPlayerHistoricDataMessage$Career;encode(Lnet/minecraft/network/FriendlyByteBuf;)V",
                    shift = At.Shift.AFTER
            ),
            cancellable = true
    )
    private static void encodeSnapshotsWithinFrameLimit(
            VaultPlayerHistoricDataMessage.S2C message,
            FriendlyByteBuf buffer,
            CallbackInfo ci) {
        VaultPlayerHistoricDataMessageMixin access = (VaultPlayerHistoricDataMessageMixin) (Object) message;
        HistoricDataPacketCap.encodeSnapshotsBounded(access.snapshots, buffer);
        ci.cancel();
    }
}
