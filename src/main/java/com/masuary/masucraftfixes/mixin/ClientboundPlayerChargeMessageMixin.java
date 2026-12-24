package com.masuary.masucraftfixes.mixin;

import com.masuary.masucraftfixes.network.ClientboundPacketGuard;
import iskallia.vault.network.message.ClientboundPlayerChargeMessage;
import net.minecraftforge.network.NetworkEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Supplier;

@Mixin(value = ClientboundPlayerChargeMessage.class, remap = false)
public class ClientboundPlayerChargeMessageMixin {

    @Inject(method = "handle", at = @At("HEAD"), cancellable = true)
    private static void rejectForgedServerBoundPacket(
            ClientboundPlayerChargeMessage message,
            Supplier<NetworkEvent.Context> contextSupplier,
            CallbackInfo callbackInfo
    ) {
        if (ClientboundPacketGuard.rejectIfServerBound(contextSupplier.get(), "ClientboundPlayerChargeMessage")) {
            callbackInfo.cancel();
        }
    }
}
