package com.masuary.masucraftfixes.mixin;

import com.masuary.masucraftfixes.network.ClientboundPacketGuard;
import iskallia.vault.network.message.ShellQuillsMessage;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

@Mixin(value = ShellQuillsMessage.class, remap = false)
public class ShellQuillsMessageMixin {

    private static final int MAX_STRIKE_POINTS = 256;
    private static final int BYTES_PER_STRIKE_POINT = Float.BYTES * 3;

    @Redirect(
            method = "decode",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/network/FriendlyByteBuf;readList(Ljava/util/function/Function;)Ljava/util/List;",
                    remap = true
            )
    )
    private static <T> List<T> readBoundedStrikePoints(
            FriendlyByteBuf buffer,
            Function<FriendlyByteBuf, T> reader
    ) {
        return ClientboundPacketGuard.readBoundedList(buffer, reader, MAX_STRIKE_POINTS, BYTES_PER_STRIKE_POINT);
    }

    @Inject(method = "handle", at = @At("HEAD"), cancellable = true)
    private static void rejectForgedServerBoundPacket(
            ShellQuillsMessage message,
            Supplier<NetworkEvent.Context> contextSupplier,
            CallbackInfo callbackInfo
    ) {
        if (ClientboundPacketGuard.rejectIfServerBound(contextSupplier.get(), "ShellQuillsMessage")) {
            callbackInfo.cancel();
        }
    }
}
