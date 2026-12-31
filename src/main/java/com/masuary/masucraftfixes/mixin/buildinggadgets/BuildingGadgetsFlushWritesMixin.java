package com.masuary.masucraftfixes.mixin.buildinggadgets;

import com.masuary.masucraftfixes.buildinggadgets.BuildingGadgetsTemplateWriter;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Priority 1100 applies after VaultIntegrations' default-1000 RETURN inject on saveAllChunks, inserting closer to
// IRETURN so this flush waits for any TemplateSave write queued by VI's post-chunk save().
@Mixin(value = MinecraftServer.class, priority = 1100)
public abstract class BuildingGadgetsFlushWritesMixin {

    @Inject(method = "saveAllChunks", at = @At("RETURN"))
    private void masucraftfixes$flushBuildingGadgetsWrites(
            boolean suppressLog, boolean flush, boolean forced, CallbackInfoReturnable<Boolean> callbackInfo) {
        if (flush) {
            BuildingGadgetsTemplateWriter.waitForQueuedWrites();
        }
    }
}
