package com.masuary.masucraftfixes.mixin.casinocraft;

import com.masuary.masucraftfixes.casinocraft.CasinoCraftAudit;
import net.minecraftforge.network.NetworkEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Supplier;

@Pseudo
@Mixin(targets = "mod.casinocraft.network.MessageStartServer$Handler", remap = false)
public abstract class MessageStartServerHandlerMixin {

    @Inject(method = "handle", at = @At("HEAD"))
    private static void auditStartPacket(@Coerce Object message, Supplier<NetworkEvent.Context> contextSupplier,
                                     CallbackInfo callbackInfo) {
        CasinoCraftAudit.onStartPacket(contextSupplier);
    }
}
