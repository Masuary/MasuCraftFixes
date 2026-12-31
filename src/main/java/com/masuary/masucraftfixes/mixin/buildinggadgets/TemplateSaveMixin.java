package com.masuary.masucraftfixes.mixin.buildinggadgets;

import com.direwolf20.buildinggadgets.common.tainted.save.TemplateSave;
import com.direwolf20.buildinggadgets.common.tainted.save.TimedDataSave;
import com.direwolf20.buildinggadgets.common.tainted.template.Template;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.UUID;

@Mixin(value = TemplateSave.class, remap = false)
public abstract class TemplateSaveMixin {

    @Inject(method = "getTemplate", at = @At("HEAD"), cancellable = true)
    private void masucraftfixes$readWithoutMarkingDirty(UUID id, CallbackInfoReturnable<Template> callbackInfo) {
        @SuppressWarnings("unchecked")
        TimedDataSaveAccessor<TimedDataSave.TimedValue> accessor =
                (TimedDataSaveAccessor<TimedDataSave.TimedValue>) (Object) this;
        Map<UUID, TimedDataSave.TimedValue> idToValue = accessor.masucraftfixes$getIdToValue();
        TimedDataSave.TimedValue existing = idToValue.get(id);
        if (existing != null) {
            callbackInfo.setReturnValue(((TemplateInfoAccessor) existing).masucraftfixes$getTemplate());
        }
    }
}
