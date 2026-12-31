package com.masuary.masucraftfixes.buildinggadgets;

import javax.annotation.Nullable;

public interface PreEncodedTemplatePacket {

    void masucraftfixes$setPreEncodedPayload(@Nullable byte[] payload);

    @Nullable
    byte[] masucraftfixes$getPreEncodedPayload();
}
