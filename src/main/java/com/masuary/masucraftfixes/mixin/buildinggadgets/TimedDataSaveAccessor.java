package com.masuary.masucraftfixes.mixin.buildinggadgets;

import com.direwolf20.buildinggadgets.common.tainted.save.TimedDataSave;
import it.unimi.dsi.fastutil.longs.Long2ObjectSortedMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Mixin(value = TimedDataSave.class, remap = false)
public interface TimedDataSaveAccessor<T extends TimedDataSave.TimedValue> {

    @Accessor("idToValue")
    Map<UUID, T> masucraftfixes$getIdToValue();

    @Accessor("timeToId")
    Long2ObjectSortedMap<Set<UUID>> masucraftfixes$getTimeToId();
}
