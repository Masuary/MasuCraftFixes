package com.masuary.masucraftfixes.buildinggadgets;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BuildingGadgetsTemplateWriterTest {

    @TempDir
    Path tempDir;

    @Test
    void coalescesQueuedWritesForSamePathToLatestPayload() throws InterruptedException {
        Path target = tempDir.resolve("buildinggadgets_template_save.dat");
        CountDownLatch firstStarted = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        List<String> written = Collections.synchronizedList(new ArrayList<>());
        AtomicInteger callNumber = new AtomicInteger();

        BuildingGadgetsTemplateWriter.WriteCoordinator<AtomicBoolean, String> coordinator =
                new BuildingGadgetsTemplateWriter.WriteCoordinator<>(
                        "test-bg-writer-coalesce",
                        (path, payload) -> {
                            int current = callNumber.incrementAndGet();
                            if (current == 1) {
                                firstStarted.countDown();
                                try {
                                    assertTrue(releaseFirst.await(5, TimeUnit.SECONDS));
                                } catch (InterruptedException interrupted) {
                                    Thread.currentThread().interrupt();
                                }
                            }
                            written.add(payload);
                            Files.writeString(path, payload, StandardCharsets.UTF_8);
                            return payload.length();
                        },
                        owner -> owner.set(true),
                        (path, failure) -> {
                            throw new AssertionError("Unexpected failure for " + path, failure);
                        });

        AtomicBoolean owner = new AtomicBoolean(false);
        coordinator.enqueue(target, owner, "v1", 10);
        assertTrue(firstStarted.await(5, TimeUnit.SECONDS));

        coordinator.enqueue(target, owner, "v2", 10);
        coordinator.enqueue(target, owner, "v3", 10);
        coordinator.enqueue(target, owner, "v4", 10);
        releaseFirst.countDown();
        coordinator.flush();

        assertEquals(List.of("v1", "v4"), written);
        assertEquals(2, coordinator.queuedWrites());
        assertEquals(2, coordinator.coalescedWrites());
        assertEquals(2, coordinator.completedWrites());
        assertEquals(0, coordinator.failedWrites());
        assertFalse(owner.get());
    }

    @Test
    void failedWriteRetriesSynchronouslyOnFlushWithoutOffThreadDirtyMark() {
        Path target = tempDir.resolve("buildinggadgets_template_save.dat");
        AtomicInteger attempts = new AtomicInteger();
        AtomicInteger loggedFailures = new AtomicInteger();

        BuildingGadgetsTemplateWriter.WriteCoordinator<AtomicBoolean, String> coordinator =
                new BuildingGadgetsTemplateWriter.WriteCoordinator<>(
                        "test-bg-writer-retry",
                        (path, payload) -> {
                            if (attempts.incrementAndGet() == 1) {
                                throw new IOException("simulated disk failure");
                            }
                            Files.writeString(path, payload, StandardCharsets.UTF_8);
                            return payload.length();
                        },
                        owner -> owner.set(true),
                        (path, failure) -> loggedFailures.incrementAndGet());

        AtomicBoolean owner = new AtomicBoolean(false);
        coordinator.enqueue(target, owner, "payload", 10);
        coordinator.flush();

        assertEquals(2, attempts.get());
        assertEquals(1, loggedFailures.get());
        assertEquals(1, coordinator.failedWrites());
        assertEquals(1, coordinator.syncFallbackWrites());
        assertEquals(1, coordinator.completedWrites());
        assertFalse(owner.get());
        assertTrue(Files.isRegularFile(target));
    }

    @Test
    void markFailedWritesDirtyRunsOnCallingThreadAfterAsyncFailure() throws InterruptedException {
        Path target = tempDir.resolve("buildinggadgets_template_save.dat");
        CountDownLatch failedLatch = new CountDownLatch(1);
        List<Thread> dirtyThreads = Collections.synchronizedList(new ArrayList<>());

        BuildingGadgetsTemplateWriter.WriteCoordinator<AtomicBoolean, String> coordinator =
                new BuildingGadgetsTemplateWriter.WriteCoordinator<>(
                        "test-bg-writer-dirty-thread",
                        (path, payload) -> {
                            failedLatch.countDown();
                            throw new IOException("simulated async failure");
                        },
                        owner -> {
                            dirtyThreads.add(Thread.currentThread());
                            owner.set(true);
                        },
                        (path, failure) -> {
                        });

        AtomicBoolean owner = new AtomicBoolean(false);
        coordinator.enqueue(target, owner, "payload", 10);
        assertTrue(failedLatch.await(5, TimeUnit.SECONDS));

        // Wait briefly until the worker records the failure and drains idle.
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (coordinator.failedWrites() == 0 && System.nanoTime() < deadline) {
            Thread.onSpinWait();
        }
        assertEquals(1, coordinator.failedWrites());
        assertFalse(owner.get());

        coordinator.markFailedWritesDirty();
        assertTrue(owner.get());
        assertEquals(List.of(Thread.currentThread()), dirtyThreads);
    }

    @Test
    void failedSyncFallbackMarksDirtyOnCallingThread() {
        Path target = tempDir.resolve("buildinggadgets_template_save.dat");
        List<Thread> dirtyThreads = Collections.synchronizedList(new ArrayList<>());

        BuildingGadgetsTemplateWriter.WriteCoordinator<AtomicBoolean, String> coordinator =
                new BuildingGadgetsTemplateWriter.WriteCoordinator<>(
                        "test-bg-writer-sync-fail",
                        (path, payload) -> {
                            throw new IOException("persistent disk failure");
                        },
                        owner -> {
                            dirtyThreads.add(Thread.currentThread());
                            owner.set(true);
                        },
                        (path, failure) -> {
                        });

        AtomicBoolean owner = new AtomicBoolean(false);
        coordinator.enqueue(target, owner, "payload", 10);
        coordinator.flush();

        assertEquals(2, coordinator.failedWrites());
        assertEquals(1, coordinator.syncFallbackWrites());
        assertEquals(0, coordinator.completedWrites());
        assertTrue(owner.get());
        assertEquals(List.of(Thread.currentThread()), dirtyThreads);
    }

    @Test
    void newerQueuedWritePreventsFailedOlderWriteFromMarkingDirty() throws InterruptedException {
        Path target = tempDir.resolve("buildinggadgets_template_save.dat");
        CountDownLatch firstStarted = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        AtomicInteger attempts = new AtomicInteger();

        BuildingGadgetsTemplateWriter.WriteCoordinator<AtomicBoolean, String> coordinator =
                new BuildingGadgetsTemplateWriter.WriteCoordinator<>(
                        "test-bg-writer-supersede",
                        (path, payload) -> {
                            if (attempts.incrementAndGet() == 1) {
                                firstStarted.countDown();
                                try {
                                    assertTrue(releaseFirst.await(5, TimeUnit.SECONDS));
                                } catch (InterruptedException interrupted) {
                                    Thread.currentThread().interrupt();
                                }
                                throw new IOException("old write failed");
                            }
                            Files.writeString(path, payload, StandardCharsets.UTF_8);
                            return payload.length();
                        },
                        owner -> owner.set(true),
                        (path, failure) -> {
                        });

        AtomicBoolean owner = new AtomicBoolean(false);
        coordinator.enqueue(target, owner, "old", 10);
        assertTrue(firstStarted.await(5, TimeUnit.SECONDS));

        coordinator.enqueue(target, owner, "new", 10);
        releaseFirst.countDown();
        coordinator.flush();

        assertFalse(owner.get());
        assertEquals(0, coordinator.syncFallbackWrites());
        assertEquals(1, coordinator.completedWrites());
        assertEquals(1, coordinator.failedWrites());
    }

    @Test
    void errorInWriterIsRecordedAndRetriedOnFlush() {
        Path target = tempDir.resolve("buildinggadgets_template_save.dat");
        AtomicInteger attempts = new AtomicInteger();

        BuildingGadgetsTemplateWriter.WriteCoordinator<AtomicBoolean, String> coordinator =
                new BuildingGadgetsTemplateWriter.WriteCoordinator<>(
                        "test-bg-writer-error",
                        (path, payload) -> {
                            if (attempts.incrementAndGet() == 1) {
                                throw new AssertionError("simulated fatal error");
                            }
                            Files.writeString(path, payload, StandardCharsets.UTF_8);
                            return payload.length();
                        },
                        owner -> owner.set(true),
                        (path, failure) -> {
                        });

        AtomicBoolean owner = new AtomicBoolean(false);
        coordinator.enqueue(target, owner, "recovered", 10);
        coordinator.flush();

        assertEquals(2, attempts.get());
        assertEquals(1, coordinator.failedWrites());
        assertEquals(1, coordinator.syncFallbackWrites());
        assertEquals(1, coordinator.completedWrites());
        assertFalse(owner.get());
        assertTrue(Files.isRegularFile(target));
    }

    @Test
    void flushWaitsForCompletionWhenInterruptedAndRestoresFlag() throws InterruptedException {
        Path target = tempDir.resolve("buildinggadgets_template_save.dat");
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicBoolean completed = new AtomicBoolean(false);

        BuildingGadgetsTemplateWriter.WriteCoordinator<AtomicBoolean, String> coordinator =
                new BuildingGadgetsTemplateWriter.WriteCoordinator<>(
                        "test-bg-writer-interrupt",
                        (path, payload) -> {
                            started.countDown();
                            try {
                                assertTrue(release.await(5, TimeUnit.SECONDS));
                            } catch (InterruptedException interrupted) {
                                Thread.currentThread().interrupt();
                            }
                            Files.writeString(path, payload, StandardCharsets.UTF_8);
                            completed.set(true);
                            return payload.length();
                        },
                        owner -> owner.set(true),
                        (path, failure) -> {
                            throw new AssertionError(failure);
                        });

        AtomicBoolean owner = new AtomicBoolean(false);
        coordinator.enqueue(target, owner, "must-finish", 10);
        assertTrue(started.await(5, TimeUnit.SECONDS));

        AtomicBoolean sawInterruptFlag = new AtomicBoolean(false);
        Thread flusher = new Thread(() -> {
            Thread.currentThread().interrupt();
            coordinator.flush();
            sawInterruptFlag.set(Thread.currentThread().isInterrupted());
        });
        flusher.start();
        Thread.sleep(50);
        assertTrue(flusher.isAlive(), "flush must keep waiting even when interrupted");
        release.countDown();
        flusher.join(5000);

        assertTrue(completed.get());
        assertTrue(sawInterruptFlag.get());
        assertTrue(Files.isRegularFile(target));
    }
}
