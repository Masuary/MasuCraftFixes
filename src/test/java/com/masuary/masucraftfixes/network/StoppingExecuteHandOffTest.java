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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StoppingExecuteHandOffTest {

    private static final class TestServerLoop extends BlockableEventLoop<Runnable> {

        private final AtomicReference<Thread> serverThread = new AtomicReference<>();

        TestServerLoop() {
            super("test-server");
        }

        void runPendingTasks() {
            runAllTasks();
        }

        void bindToCurrentThread() {
            serverThread.set(Thread.currentThread());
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
    void offThreadCallWhileStoppingDoesNotBlockWhenServerThreadWaitsForWorker() throws Exception {
        TestServerLoop server = new TestServerLoop();
        AtomicBoolean running = new AtomicBoolean(false);
        List<String> executedOnThreads = new CopyOnWriteArrayList<>();
        CountDownLatch workerFinished = new CountDownLatch(1);
        AtomicReference<Boolean> workerHandedOff = new AtomicReference<>();
        AtomicReference<Boolean> workerFinishedInTime = new AtomicReference<>();

        Thread serverThread = new Thread(() -> {
            server.bindToCurrentThread();
            Thread worker = new Thread(() -> {
                workerHandedOff.set(StoppingExecuteHandOff.handOffIfStopping(
                        server, running::get, () -> executedOnThreads.add(Thread.currentThread().getName())));
                workerFinished.countDown();
            }, "luckperms-worker-7");
            worker.start();
            try {
                workerFinishedInTime.set(workerFinished.await(5, TimeUnit.SECONDS));
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("server thread interrupted", interrupted);
            }
            server.runPendingTasks();
        }, "Server thread");
        serverThread.start();
        serverThread.join(TimeUnit.SECONDS.toMillis(10));

        assertEquals(Boolean.TRUE, workerFinishedInTime.get(), "the worker waited for the blocked server thread");
        assertEquals(Boolean.TRUE, workerHandedOff.get());
        assertEquals(List.of("Server thread"), executedOnThreads);
    }

    @Test
    void offThreadCallWhileRunningReturnsFalseWithoutQueueing() throws Exception {
        TestServerLoop server = new TestServerLoop();
        AtomicBoolean running = new AtomicBoolean(true);
        AtomicReference<Boolean> handedOff = new AtomicReference<>();

        Thread serverThread = new Thread(() -> {
            server.bindToCurrentThread();
            Thread worker = new Thread(() -> {
                handedOff.set(StoppingExecuteHandOff.handOffIfStopping(server, running::get, () -> {
                    throw new AssertionError("task must not be queued while running");
                }));
            }, "luckperms-worker-7");
            worker.start();
            try {
                worker.join(TimeUnit.SECONDS.toMillis(5));
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("server thread interrupted", interrupted);
            }
        }, "Server thread");
        serverThread.start();
        serverThread.join(TimeUnit.SECONDS.toMillis(10));

        assertFalse(handedOff.get());
        assertEquals(0, server.getPendingTasksCount());
    }

    @Test
    void serverThreadCallWhileStoppingReturnsFalseWithoutQueueing() throws Exception {
        TestServerLoop server = new TestServerLoop();
        AtomicBoolean running = new AtomicBoolean(false);
        AtomicReference<Boolean> handedOff = new AtomicReference<>();

        Thread serverThread = new Thread(() -> {
            server.bindToCurrentThread();
            handedOff.set(StoppingExecuteHandOff.handOffIfStopping(server, running::get, () -> {
                throw new AssertionError("task must not be queued on the server thread");
            }));
        }, "Server thread");
        serverThread.start();
        serverThread.join(TimeUnit.SECONDS.toMillis(10));

        assertFalse(handedOff.get());
        assertEquals(0, server.getPendingTasksCount());
        assertTrue(server.getPendingTasksCount() == 0);
    }
}
