package com.masuary.masucraftfixes.mixin.buildinggadgets;

import com.direwolf20.buildinggadgets.common.tainted.template.Template;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "com.direwolf20.buildinggadgets.common.tainted.save.TemplateSave$TemplateInfo", remap = false)
public interface TemplateInfoAccessor {

    @Accessor("template")
    Template masucraftfixes$getTemplate();

    @Accessor("template")
    void masucraftfixes$setTemplate(Template template);
}
