package com.masuary.masucraftfixes.mixin;

import com.masuary.masucraftfixes.network.StoppingExecuteHandOff;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.thread.BlockableEventLoop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockableEventLoop.class)
public abstract class BlockableEventLoopMixin<R extends Runnable> {

    @Shadow
    protected abstract R wrapRunnable(Runnable runnable);

    @Shadow
    public abstract void tell(R task);

    @Inject(method = "executeBlocking", at = @At("HEAD"), cancellable = true)
    private void masucraftfixes$handOffExecuteBlockingWhileStopping(Runnable runnable, CallbackInfo callbackInfo) {
        if (!((Object) this instanceof MinecraftServer server) || server.isSameThread()) {
            return;
        }
        StoppingExecuteHandOff.Action action = StoppingExecuteHandOff.decideOffThreadAction(
                server, server.isRunning(), server.isStopped(), runnable);
        if (action == StoppingExecuteHandOff.Action.PROCEED) {
            return;
        }
        if (action == StoppingExecuteHandOff.Action.ENQUEUE) {
            this.tell(this.wrapRunnable(runnable));
        }
        callbackInfo.cancel();
    }
}
