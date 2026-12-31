package com.masuary.masucraftfixes.mixin.buildinggadgets;

import com.direwolf20.buildinggadgets.common.network.packets.PacketRequestTemplate;
import com.direwolf20.buildinggadgets.common.network.packets.UUIDPacket;
import com.masuary.masucraftfixes.buildinggadgets.BuildingGadgetsTemplateTransfer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.network.NetworkEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;
import java.util.function.Supplier;

@Mixin(value = PacketRequestTemplate.class, remap = false)
public abstract class PacketRequestTemplateMixin extends UUIDPacket {

    private PacketRequestTemplateMixin(UUID id) {
        super(id);
    }

    @Inject(method = "handle", at = @At("HEAD"), cancellable = true)
    private void masucraftfixes$handleServerTemplateRequestOffThread(
            Supplier<NetworkEvent.Context> contextSupplier, CallbackInfo callbackInfo) {
        NetworkEvent.Context context = contextSupplier.get();
        if (context.getDirection().getReceptionSide() == LogicalSide.SERVER) {
            context.enqueueWork(() -> {
                ServerPlayer sender = context.getSender();
                if (sender != null) {
                    BuildingGadgetsTemplateTransfer.handleRequest(sender, this.getId());
                }
            });
            context.setPacketHandled(true);
            callbackInfo.cancel();
        }
    }
}
