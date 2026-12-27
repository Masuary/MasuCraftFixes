package com.masuary.masucraftfixes.network;

import net.minecraft.util.thread.BlockableEventLoop;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StoppingExecuteHandOffTest {

    private static final class TestServerLoop extends BlockableEventLoop<Runnable> {

        private final AtomicReference<Thread> serverThread = new AtomicReference<>();
        private final AtomicBoolean stopped = new AtomicBoolean(false);

        TestServerLoop() {
            super("test-server");
        }

        void setStopped(boolean value) {
            stopped.set(value);
        }

        void enqueueDirect(Runnable runnable) {
            tell(wrapRunnable(runnable));
        }

        void runPendingTasks() {
            runAllTasks();
        }

        void bindToCurrentThread() {
            serverThread.set(Thread.currentThread());
        }

        @Override
        protected boolean scheduleExecutables() {
            return super.scheduleExecutables() && !stopped.get();
        }

        @Override
        protected Runnable wrapRunnable(Runnable runnable) {
            return runnable;
        }

        @Override
        protected boolean shouldRun(Runnable runnable) {
            return true;
        }

        @Override
        protected Thread getRunningThread() {
            return serverThread.get();
        }
    }

    @Test
    void offThreadCallWhileStoppingBeforeStoppedEnqueuesWithoutBlockingWhenServerThreadWaitsForWorker() throws Exception {
        TestServerLoop server = new TestServerLoop();
        List<String> executedOnThreads = new CopyOnWriteArrayList<>();
        CountDownLatch workerFinished = new CountDownLatch(1);
        AtomicReference<StoppingExecuteHandOff.Action> workerAction = new AtomicReference<>();
        AtomicReference<Boolean> workerFinishedInTime = new AtomicReference<>();

        Thread serverThread = new Thread(() -> {
            server.bindToCurrentThread();
            Thread worker = new Thread(() -> {
                Runnable task = () -> executedOnThreads.add(Thread.currentThread().getName());
                StoppingExecuteHandOff.Action action = StoppingExecuteHandOff.decideOffThreadAction(
                        server, false, false, task);
                workerAction.set(action);
                if (action == StoppingExecuteHandOff.Action.ENQUEUE) {
                    server.setStopped(true);
                    server.enqueueDirect(task);
                }
                workerFinished.countDown();
            }, "luckperms-worker-7");
            worker.start();
            try {
                workerFinishedInTime.set(workerFinished.await(5, TimeUnit.SECONDS));
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("server thread interrupted", interrupted);
            }
            assertEquals(List.of(), executedOnThreads);
            server.runPendingTasks();
        }, "Server thread");
        serverThread.start();
        serverThread.join(TimeUnit.SECONDS.toMillis(10));

        assertEquals(Boolean.TRUE, workerFinishedInTime.get(), "the worker waited for the blocked server thread");
        assertEquals(StoppingExecuteHandOff.Action.ENQUEUE, workerAction.get());
        assertEquals(List.of("Server thread"), executedOnThreads);
    }

    @Test
    void offThreadCallWhileStoppedDropsInsteadOfRunningOnWorkerThread() {
        TestServerLoop server = new TestServerLoop();
        server.setStopped(true);

        StoppingExecuteHandOff.Action action = StoppingExecuteHandOff.decideOffThreadAction(
                server, false, true, () -> {
                    throw new AssertionError("stopped task must be dropped, not executed");
                });

        assertEquals(StoppingExecuteHandOff.Action.DROP, action);
        assertEquals(0, server.getPendingTasksCount());
    }

    @Test
    void offThreadCallDuringCrashShutdownDropsWhenStoppedEvenIfRunningStillTrue() {
        TestServerLoop server = new TestServerLoop();
        server.setStopped(true);

        StoppingExecuteHandOff.Action action = StoppingExecuteHandOff.decideOffThreadAction(
                server, true, true, () -> {
                    throw new AssertionError("crash-path stopped task must be dropped");
                });

        assertEquals(StoppingExecuteHandOff.Action.DROP, action);
        assertEquals(0, server.getPendingTasksCount());
    }

    @Test
    void offThreadCallWhileRunningAndNotStoppedProceeds() {
        TestServerLoop server = new TestServerLoop();

        StoppingExecuteHandOff.Action action = StoppingExecuteHandOff.decideOffThreadAction(
                server, true, false, () -> {
                    throw new AssertionError("task must not be queued while running");
                });

        assertEquals(StoppingExecuteHandOff.Action.PROCEED, action);
        assertEquals(0, server.getPendingTasksCount());
    }

    @Test
    void nullRunnableWhileStoppingOrStoppedFailsFast() {
        TestServerLoop server = new TestServerLoop();

        assertThrows(NullPointerException.class,
                () -> StoppingExecuteHandOff.decideOffThreadAction(server, false, false, null));
        assertThrows(NullPointerException.class,
                () -> StoppingExecuteHandOff.decideOffThreadAction(server, false, true, null));
    }
}
