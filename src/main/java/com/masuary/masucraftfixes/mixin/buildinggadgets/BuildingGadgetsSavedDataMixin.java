package com.masuary.masucraftfixes.mixin.buildinggadgets;

import com.masuary.masucraftfixes.buildinggadgets.BuildingGadgetsTemplateWriter;
import net.minecraft.world.level.saveddata.SavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.File;

@Mixin(SavedData.class)
public abstract class BuildingGadgetsSavedDataMixin {

    @Inject(method = "save(Ljava/io/File;)V", at = @At("HEAD"), cancellable = true)
    private void masucraftfixes$saveBuildingGadgetsTemplatesAsync(File file, CallbackInfo callbackInfo) {
        if (BuildingGadgetsTemplateWriter.TEMPLATE_SAVE_CLASS_NAME.equals(this.getClass().getName())) {
            BuildingGadgetsTemplateWriter.save((SavedData) (Object) this, file);
            callbackInfo.cancel();
        }
    }
}
