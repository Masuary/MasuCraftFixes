package com.masuary.masucraftfixes.buildinggadgets;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class BuildingGadgetsTemplateTransferTest {

    @Test
    void cachesByTemplateIdentityAndInvalidatesOnReplacementInstance() {
        AtomicInteger encodes = new AtomicInteger();
        BuildingGadgetsTemplateTransfer.TransferCoordinator<Object> coordinator =
                new BuildingGadgetsTemplateTransfer.TransferCoordinator<>(
                        Runnable::run,
                        template -> {
                            int n = encodes.incrementAndGet();
                            return new byte[]{(byte) n};
                        },
                        8,
                        4096,
                        2048,
                        32,
                        8,
                        (id, failure) -> {
                            throw new AssertionError("Unexpected encode failure for " + id, failure);
                        });

        UUID player = UUID.randomUUID();
        UUID templateId = UUID.randomUUID();
        Object firstTemplate = new Object();
        Object secondTemplate = new Object();
        List<byte[]> received = new ArrayList<>();

        assertEquals(
                BuildingGadgetsTemplateTransfer.DispatchResult.QUEUED,
                coordinator.request(player, templateId, firstTemplate, Runnable::run, received::add));
        assertEquals(
                BuildingGadgetsTemplateTransfer.DispatchResult.CACHE_HIT,
                coordinator.request(player, templateId, firstTemplate, Runnable::run, received::add));
        assertEquals(
                BuildingGadgetsTemplateTransfer.DispatchResult.QUEUED,
                coordinator.request(player, templateId, secondTemplate, Runnable::run, received::add));

        assertEquals(2, encodes.get());
        assertEquals(1, coordinator.cacheHits());
        assertEquals(2, coordinator.cacheMisses());
        assertArrayEquals(new byte[]{1}, received.get(0));
        assertSame(received.get(0), received.get(1));
        assertArrayEquals(new byte[]{2}, received.get(2));
    }

    @Test
    void enforcesEntryCountByteBudgetAndMaxEntryCap() {
        BuildingGadgetsTemplateTransfer.TransferCoordinator<byte[]> coordinator =
                new BuildingGadgetsTemplateTransfer.TransferCoordinator<>(
                        Runnable::run,
                        payload -> payload,
                        2,
                        10,
                        6,
                        32,
                        8,
                        (id, failure) -> {
                            throw new AssertionError(failure);
                        });

        UUID player = UUID.randomUUID();
        byte[] fourA = new byte[4];
        byte[] fourB = new byte[4];
        byte[] fiveC = new byte[5];
        byte[] oversized = new byte[7];

        coordinator.request(player, UUID.randomUUID(), fourA, Runnable::run, bytes -> {
        });
        coordinator.request(player, UUID.randomUUID(), fourB, Runnable::run, bytes -> {
        });
        assertEquals(2, coordinator.cacheSize());
        assertEquals(8, coordinator.cachedBytes());

        coordinator.request(player, UUID.randomUUID(), fiveC, Runnable::run, bytes -> {
        });
        assertEquals(2, coordinator.cacheSize());
        assertEquals(9, coordinator.cachedBytes());

        coordinator.request(player, UUID.randomUUID(), oversized, Runnable::run, bytes -> {
        });
        assertEquals(2, coordinator.cacheSize());
        assertEquals(9, coordinator.cachedBytes());
    }

    @Test
    void dedupsSamePlayerTemplateAndEnforcesInFlightCap() {
        List<Runnable> queuedTasks = new ArrayList<>();
        BuildingGadgetsTemplateTransfer.TransferCoordinator<Object> coordinator =
                new BuildingGadgetsTemplateTransfer.TransferCoordinator<>(
                        queuedTasks::add,
                        template -> new byte[]{1},
                        8,
                        1024,
                        512,
                        2,
                        2,
                        (id, failure) -> {
                            throw new AssertionError(failure);
                        });

        UUID playerA = UUID.randomUUID();
        UUID playerB = UUID.randomUUID();
        UUID templateOne = UUID.randomUUID();
        UUID templateTwo = UUID.randomUUID();
        UUID templateThree = UUID.randomUUID();
        Object obj = new Object();

        assertEquals(
                BuildingGadgetsTemplateTransfer.DispatchResult.QUEUED,
                coordinator.request(playerA, templateOne, obj, Runnable::run, bytes -> {
                }));
        assertEquals(
                BuildingGadgetsTemplateTransfer.DispatchResult.DEDUPED,
                coordinator.request(playerA, templateOne, obj, Runnable::run, bytes -> {
                }));
        assertEquals(
                BuildingGadgetsTemplateTransfer.DispatchResult.QUEUED,
                coordinator.request(playerB, templateTwo, obj, Runnable::run, bytes -> {
                }));
        assertEquals(
                BuildingGadgetsTemplateTransfer.DispatchResult.DROPPED_BUSY,
                coordinator.request(playerA, templateThree, obj, Runnable::run, bytes -> {
                }));

        assertEquals(2, coordinator.inFlightCount());
        assertEquals(1, coordinator.dedupedRequests());
        assertEquals(1, coordinator.droppedBusyRequests());

        queuedTasks.forEach(Runnable::run);
        assertEquals(0, coordinator.inFlightCount());
        assertEquals(0, coordinator.inFlightCountForPlayer(playerA));
        assertEquals(0, coordinator.inFlightCountForPlayer(playerB));
    }

    @Test
    void enforcesPerPlayerCapWithoutStarvingOtherPlayers() {
        List<Runnable> queuedTasks = new ArrayList<>();
        BuildingGadgetsTemplateTransfer.TransferCoordinator<Object> coordinator =
                new BuildingGadgetsTemplateTransfer.TransferCoordinator<>(
                        queuedTasks::add,
                        template -> new byte[]{1},
                        8,
                        1024,
                        512,
                        4,
                        2,
                        (id, failure) -> {
                            throw new AssertionError(failure);
                        });

        UUID playerA = UUID.randomUUID();
        UUID playerB = UUID.randomUUID();
        Object obj = new Object();

        assertEquals(
                BuildingGadgetsTemplateTransfer.DispatchResult.QUEUED,
                coordinator.request(playerA, UUID.randomUUID(), obj, Runnable::run, bytes -> {
                }));
        assertEquals(
                BuildingGadgetsTemplateTransfer.DispatchResult.QUEUED,
                coordinator.request(playerA, UUID.randomUUID(), obj, Runnable::run, bytes -> {
                }));
        assertEquals(
                BuildingGadgetsTemplateTransfer.DispatchResult.DROPPED_BUSY,
                coordinator.request(playerA, UUID.randomUUID(), obj, Runnable::run, bytes -> {
                }));
        assertEquals(
                BuildingGadgetsTemplateTransfer.DispatchResult.QUEUED,
                coordinator.request(playerB, UUID.randomUUID(), obj, Runnable::run, bytes -> {
                }));

        assertEquals(2, coordinator.inFlightCountForPlayer(playerA));
        assertEquals(1, coordinator.inFlightCountForPlayer(playerB));
        assertEquals(3, coordinator.inFlightCount());

        queuedTasks.forEach(Runnable::run);
        assertEquals(0, coordinator.inFlightCount());
        assertEquals(0, coordinator.inFlightCountForPlayer(playerA));
        assertEquals(0, coordinator.inFlightCountForPlayer(playerB));
    }

    @Test
    void replacedTemplateWhileInFlightIsNotDedupedAgainstOlderInstance() {
        List<Runnable> queuedTasks = new ArrayList<>();
        AtomicInteger encodes = new AtomicInteger();
        BuildingGadgetsTemplateTransfer.TransferCoordinator<Object> coordinator =
                new BuildingGadgetsTemplateTransfer.TransferCoordinator<>(
                        queuedTasks::add,
                        template -> new byte[]{(byte) encodes.incrementAndGet()},
                        8,
                        1024,
                        512,
                        4,
                        4,
                        (id, failure) -> {
                            throw new AssertionError(failure);
                        });

        UUID player = UUID.randomUUID();
        UUID templateId = UUID.randomUUID();
        Object v1 = new Object();
        Object v2 = new Object();
        List<byte[]> delivered = new ArrayList<>();

        assertEquals(
                BuildingGadgetsTemplateTransfer.DispatchResult.QUEUED,
                coordinator.request(player, templateId, v1, Runnable::run, delivered::add));
        assertEquals(
                BuildingGadgetsTemplateTransfer.DispatchResult.DEDUPED,
                coordinator.request(player, templateId, v1, Runnable::run, delivered::add));
        assertEquals(
                BuildingGadgetsTemplateTransfer.DispatchResult.QUEUED,
                coordinator.request(player, templateId, v2, Runnable::run, delivered::add));
        assertEquals(
                BuildingGadgetsTemplateTransfer.DispatchResult.DEDUPED,
                coordinator.request(player, templateId, v2, Runnable::run, delivered::add));

        queuedTasks.forEach(Runnable::run);
        assertEquals(2, encodes.get());
        assertEquals(2, delivered.size());
        assertEquals(0, coordinator.inFlightCount());
        assertEquals(0, coordinator.inFlightCountForPlayer(player));
    }

    @Test
    void clearsCacheAndReleasesInFlightSlotOnEncodeFailure() {
        AtomicReference<Throwable> logged = new AtomicReference<>();
        BuildingGadgetsTemplateTransfer.TransferCoordinator<Object> coordinator =
                new BuildingGadgetsTemplateTransfer.TransferCoordinator<>(
                        Runnable::run,
                        template -> {
                            throw new IllegalStateException("encode boom");
                        },
                        8,
                        1024,
                        512,
                        2,
                        2,
                        (id, failure) -> logged.set(failure));

        UUID player = UUID.randomUUID();
        coordinator.request(player, UUID.randomUUID(), new Object(), Runnable::run, bytes -> {
            throw new AssertionError("Should not deliver failed encode");
        });

        assertEquals(0, coordinator.inFlightCount());
        assertEquals(0, coordinator.inFlightCountForPlayer(player));
        assertEquals(1, coordinator.failedEncodes());
        assertEquals("encode boom", logged.get().getMessage());
        coordinator.clear();
        assertEquals(0, coordinator.cacheSize());
        assertEquals(0, coordinator.cachedBytes());
    }

    @Test
    void concurrentPlayersEncodeUncachedTemplateOnlyOnceAndClearBlocksStaleInsert() {
        List<Runnable> queuedTasks = new ArrayList<>();
        AtomicInteger encodes = new AtomicInteger();
        BuildingGadgetsTemplateTransfer.TransferCoordinator<Object> coordinator =
                new BuildingGadgetsTemplateTransfer.TransferCoordinator<>(
                        queuedTasks::add,
                        template -> {
                            encodes.incrementAndGet();
                            return new byte[]{1, 2, 3};
                        },
                        8,
                        1024,
                        512,
                        4,
                        4,
                        (id, failure) -> {
                            throw new AssertionError(failure);
                        });

        UUID playerA = UUID.randomUUID();
        UUID playerB = UUID.randomUUID();
        UUID templateId = UUID.randomUUID();
        Object template = new Object();
        List<byte[]> delivered = new ArrayList<>();

        assertEquals(
                BuildingGadgetsTemplateTransfer.DispatchResult.QUEUED,
                coordinator.request(playerA, templateId, template, Runnable::run, delivered::add));
        assertEquals(
                BuildingGadgetsTemplateTransfer.DispatchResult.QUEUED,
                coordinator.request(playerB, templateId, template, Runnable::run, delivered::add));

        queuedTasks.forEach(Runnable::run);
        assertEquals(1, encodes.get());
        assertEquals(2, delivered.size());
        assertSame(delivered.get(0), delivered.get(1));

        queuedTasks.clear();
        UUID staleTemplateId = UUID.randomUUID();
        coordinator.request(playerA, staleTemplateId, new Object(), Runnable::run, bytes -> {
        });
        coordinator.clear();
        coordinator.request(playerB, UUID.randomUUID(), new Object(), Runnable::run, bytes -> {
        });
        coordinator.clear();
        queuedTasks.forEach(Runnable::run);
        assertEquals(0, coordinator.cacheSize());
        assertEquals(0, coordinator.cachedBytes());
    }
}
