package com.masuary.masucraftfixes.network;

import com.masuary.masucraftfixes.MasuCraftFixes;

import java.util.Collections;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;

public final class StoppingExecuteHandOff {

    public enum Action {
        PROCEED,
        ENQUEUE,
        DROP
    }

    private static final Object LOG_LOCK = new Object();
    private static final Set<Object> WARNED_QUEUED = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<Object> WARNED_DROPPED = Collections.newSetFromMap(new WeakHashMap<>());

    private StoppingExecuteHandOff() {
    }

    public static Action decideOffThreadAction(
            Object serverKey, boolean isRunning, boolean isStopped, Runnable runnable) {
        if (isRunning && !isStopped) {
            return Action.PROCEED;
        }
        Objects.requireNonNull(runnable, "runnable");
        String threadName = Thread.currentThread().getName();
        if (isStopped) {
            if (markFirstWarning(WARNED_DROPPED, serverKey)) {
                MasuCraftFixes.LOGGER.warn(
                        "Dropped off-thread executeBlocking task from {} because the server is already stopped (further stopped tasks logged at debug)",
                        threadName);
            } else {
                MasuCraftFixes.LOGGER.debug(
                        "Dropped off-thread executeBlocking task from {} because the server is already stopped",
                        threadName);
            }
            return Action.DROP;
        }
        if (markFirstWarning(WARNED_QUEUED, serverKey)) {
            MasuCraftFixes.LOGGER.warn(
                    "Queued off-thread executeBlocking task from {} instead of waiting while the server is stopping (further stopping tasks logged at debug)",
                    threadName);
        } else {
            MasuCraftFixes.LOGGER.debug(
                    "Queued off-thread executeBlocking task from {} instead of waiting while the server is stopping",
                    threadName);
        }
        return Action.ENQUEUE;
    }

    private static boolean markFirstWarning(Set<Object> warnedSet, Object serverKey) {
        synchronized (LOG_LOCK) {
            return warnedSet.add(serverKey);
        }
    }
}
