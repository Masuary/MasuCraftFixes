package com.masuary.masucraftfixes.mixin;

import com.masuary.masucraftfixes.network.StoppingExecuteHandOff;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.thread.BlockableEventLoop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockableEventLoop.class)
public abstract class BlockableEventLoopMixin {

    @Inject(method = "executeBlocking", at = @At("HEAD"), cancellable = true)
    private void masucraftfixes$handOffExecuteBlockingWhileStopping(Runnable runnable, CallbackInfo callbackInfo) {
        if ((Object) this instanceof MinecraftServer server
                && StoppingExecuteHandOff.handOffIfStopping(server, server::isRunning, runnable)) {
            callbackInfo.cancel();
        }
    }
}
