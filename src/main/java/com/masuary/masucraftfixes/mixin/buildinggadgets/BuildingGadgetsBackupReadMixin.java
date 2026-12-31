package com.masuary.masucraftfixes.mixin.buildinggadgets;

import com.masuary.masucraftfixes.buildinggadgets.BuildingGadgetsBackupReader;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.File;
import java.util.function.Function;

@Mixin(DimensionDataStorage.class)
public abstract class BuildingGadgetsBackupReadMixin {

    @Shadow
    @Final
    private File dataFolder;

    @Inject(method = "readSavedData", at = @At("HEAD"), cancellable = true)
    private <T extends SavedData> void masucraftfixes$readBuildingGadgetsWithBackupFallback(
            Function<CompoundTag, T> reader, String name, CallbackInfoReturnable<T> callbackInfo) {
        if (BuildingGadgetsBackupReader.TEMPLATE_SAVE_NAME.equals(name)) {
            File mainFile = new File(this.dataFolder, name + ".dat");
            callbackInfo.setReturnValue(BuildingGadgetsBackupReader.readWithBackupFallback(mainFile, reader));
        }
    }
}
