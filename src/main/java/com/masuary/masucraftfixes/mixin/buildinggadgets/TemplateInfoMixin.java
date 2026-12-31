package com.masuary.masucraftfixes.mixin.buildinggadgets;

import com.direwolf20.buildinggadgets.common.tainted.template.Template;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "com.direwolf20.buildinggadgets.common.tainted.save.TemplateSave$TemplateInfo", remap = false)
public abstract class TemplateInfoMixin {

    @Shadow
    private Template template;

    @Inject(method = "write", at = @At("HEAD"))
    private void masucraftfixes$normalizeBeforeWrite(CallbackInfoReturnable<CompoundTag> callbackInfo) {
        if (this.template != null) {
            this.template = this.template.normalize();
        }
    }
}
