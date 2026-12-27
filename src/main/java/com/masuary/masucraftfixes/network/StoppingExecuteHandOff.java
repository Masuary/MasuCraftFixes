package com.masuary.masucraftfixes.network;

import com.masuary.masucraftfixes.MasuCraftFixes;
import net.minecraft.util.thread.BlockableEventLoop;

import java.util.function.BooleanSupplier;

public final class StoppingExecuteHandOff {

    private StoppingExecuteHandOff() {
    }

    public static boolean handOffIfStopping(BlockableEventLoop<?> loop, BooleanSupplier isRunning, Runnable runnable) {
        if (loop.isSameThread() || isRunning.getAsBoolean()) {
            return false;
        }
        MasuCraftFixes.LOGGER.warn("Queued off-thread executeBlocking task from {} instead of waiting while the server is stopping",
                Thread.currentThread().getName());
        loop.execute(runnable);
        return true;
    }
}
