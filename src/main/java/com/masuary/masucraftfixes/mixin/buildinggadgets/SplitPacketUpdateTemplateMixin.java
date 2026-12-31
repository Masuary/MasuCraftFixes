package com.masuary.masucraftfixes.mixin.buildinggadgets;

import com.direwolf20.buildinggadgets.common.network.packets.SplitPacketUpdateTemplate;
import com.direwolf20.buildinggadgets.common.network.packets.UUIDPacket;
import com.masuary.masucraftfixes.buildinggadgets.PreEncodedTemplatePacket;
import net.minecraft.network.FriendlyByteBuf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import javax.annotation.Nullable;
import java.util.UUID;

@Mixin(value = SplitPacketUpdateTemplate.class, remap = false)
public abstract class SplitPacketUpdateTemplateMixin extends UUIDPacket implements PreEncodedTemplatePacket {

    @Unique
    @Nullable
    private byte[] masucraftfixes$preEncodedPayload;

    private SplitPacketUpdateTemplateMixin(UUID id) {
        super(id);
    }

    @Override
    public void masucraftfixes$setPreEncodedPayload(@Nullable byte[] payload) {
        this.masucraftfixes$preEncodedPayload = payload;
    }

    @Override
    @Nullable
    public byte[] masucraftfixes$getPreEncodedPayload() {
        return this.masucraftfixes$preEncodedPayload;
    }

    @Inject(method = "encode", at = @At("HEAD"), cancellable = true)
    private void masucraftfixes$writePreEncodedPayload(FriendlyByteBuf buffer, CallbackInfo callbackInfo) {
        byte[] payload = this.masucraftfixes$preEncodedPayload;
        if (payload != null) {
            buffer.writeUUID(this.getId());
            buffer.writeBytes(payload);
            callbackInfo.cancel();
        }
    }
}
