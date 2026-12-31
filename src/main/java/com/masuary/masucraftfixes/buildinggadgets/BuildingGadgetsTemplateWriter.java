package com.masuary.masucraftfixes.buildinggadgets;

import com.masuary.masucraftfixes.MasuCraftFixes;
import net.minecraft.SharedConstants;
import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.io.File;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

public final class BuildingGadgetsTemplateWriter {

    public static final String TEMPLATE_SAVE_CLASS_NAME =
            "com.direwolf20.buildinggadgets.common.tainted.save.TemplateSave";
    private static final String DATA_KEY = "data";
    private static final String DATA_VERSION_KEY = "DataVersion";

    private static final WriteCoordinator<SavedData, CompoundTag> COORDINATOR = new WriteCoordinator<>(
            "MasuCraftFixes-BuildingGadgetsWriter",
            BuildingGadgetsTemplateWriter::writeAtomically,
            SavedData::setDirty,
            (file, failure) -> MasuCraftFixes.LOGGER.error(
                    "Could not save {} in background; keeping dirty for retry on next save or flush",
                    file.getFileName(), failure));

    private BuildingGadgetsTemplateWriter() {
    }

    public static void save(SavedData data, File file) {
        COORDINATOR.markFailedWritesDirty();
        if (!data.isDirty()) {
            COORDINATOR.recordSkippedCleanSave();
            return;
        }
        long serializeStart = System.nanoTime();
        CompoundTag fileTag = new CompoundTag();
        // In Building Gadgets 3.13.2, Template.serialize(true), TemplateHeader.toNBT(true), BlockData.serialize, and
        // NBTTileEntityData.getNBT allocate fresh tags (requiredMaterials is null in stock NBTTileEntityData.ofTile,
        // and deserialized materials carry fresh tags), so no full-tree copy is needed on the server thread.
        fileTag.put(DATA_KEY, data.save(new CompoundTag()));
        fileTag.putInt(DATA_VERSION_KEY, SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        long serializeNanos = System.nanoTime() - serializeStart;
        data.setDirty(false);
        COORDINATOR.enqueue(file.toPath().toAbsolutePath().normalize(), data, fileTag, serializeNanos);
    }

    public static void waitForQueuedWrites() {
        COORDINATOR.flush();
    }

    public static String statusSummary() {
        return COORDINATOR.statusSummary();
    }

    private static long writeAtomically(Path file, CompoundTag fileTag) throws IOException {
        Path parent = file.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path writingPath = BuildingGadgetsBackupReader.withSuffix(file, BuildingGadgetsBackupReader.WRITING_SUFFIX);
        Path backupPath = BuildingGadgetsBackupReader.withSuffix(file, BuildingGadgetsBackupReader.BACKUP_SUFFIX);
        File writingFile = writingPath.toFile();
        NbtIo.writeCompressed(fileTag, writingFile);
        try (FileChannel channel = FileChannel.open(writingPath, StandardOpenOption.WRITE)) {
            channel.force(true);
        }
        long bytes = Files.size(writingPath);
        Util.safeReplaceFile(file.toFile(), writingFile, backupPath.toFile());
        if (writingFile.exists()) {
            throw new IOException("Could not swap in " + file.getFileName());
        }
        return bytes;
    }

    public static final class ServerStopListener {

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void onServerStopped(ServerStoppedEvent event) {
            COORDINATOR.flush();
            BuildingGadgetsTemplateTransfer.clearOnServerStop();
        }
    }

    @FunctionalInterface
    interface PayloadWriter<P> {
        long write(Path target, P payload) throws IOException;
    }

    @FunctionalInterface
    interface DirtyMarker<D> {
        void markDirty(D owner);
    }

    @FunctionalInterface
    interface FailureLogger {
        void log(Path target, Throwable failure);
    }

    static final class WriteCoordinator<D, P> {

        private final Object lock = new Object();
        private final String threadName;
        private final PayloadWriter<P> writer;
        private final DirtyMarker<D> dirtyMarker;
        private final FailureLogger failureLogger;
        private final Map<Path, PendingWrite<D, P>> pendingByPath = new LinkedHashMap<>();
        private final Deque<FailedWrite<D, P>> failedWrites = new ArrayDeque<>();
        private Thread workerThread;
        private boolean workerRunning;
        private Path inFlightPath;

        private final AtomicLong queuedWrites = new AtomicLong();
        private final AtomicLong coalescedWrites = new AtomicLong();
        private final AtomicLong completedWrites = new AtomicLong();
        private final AtomicLong failedWriteCount = new AtomicLong();
        private final AtomicLong syncFallbackWrites = new AtomicLong();
        private final AtomicLong skippedCleanSaves = new AtomicLong();
        private final AtomicLong lastSerializeNanos = new AtomicLong();
        private final AtomicLong lastWriteNanos = new AtomicLong();
        private final AtomicLong lastFileBytes = new AtomicLong();

        WriteCoordinator(
                String threadName,
                PayloadWriter<P> writer,
                DirtyMarker<D> dirtyMarker,
                FailureLogger failureLogger) {
            this.threadName = Objects.requireNonNull(threadName);
            this.writer = Objects.requireNonNull(writer);
            this.dirtyMarker = Objects.requireNonNull(dirtyMarker);
            this.failureLogger = Objects.requireNonNull(failureLogger);
        }

        void recordSkippedCleanSave() {
            skippedCleanSaves.incrementAndGet();
        }

        void markFailedWritesDirty() {
            Deque<D> toDirty = null;
            synchronized (lock) {
                while (!failedWrites.isEmpty()) {
                    if (toDirty == null) {
                        toDirty = new ArrayDeque<>();
                    }
                    toDirty.add(failedWrites.poll().owner);
                }
            }
            if (toDirty != null) {
                for (D owner : toDirty) {
                    dirtyMarker.markDirty(owner);
                }
            }
        }

        void enqueue(Path normalizedPath, D owner, P payload, long serializeNanos) {
            lastSerializeNanos.set(serializeNanos);
            synchronized (lock) {
                PendingWrite<D, P> replaced = pendingByPath.put(normalizedPath, new PendingWrite<>(normalizedPath, owner, payload));
                if (replaced != null) {
                    coalescedWrites.incrementAndGet();
                } else {
                    queuedWrites.incrementAndGet();
                }
                failedWrites.removeIf(failed -> failed.path.equals(normalizedPath));
                ensureWorkerStartedLocked();
                lock.notifyAll();
            }
        }

        void flush() {
            boolean interrupted = false;
            synchronized (lock) {
                while (workerRunning || !pendingByPath.isEmpty() || inFlightPath != null) {
                    if (!workerRunning && !pendingByPath.isEmpty()) {
                        ensureWorkerStartedLocked();
                    }
                    try {
                        lock.wait();
                    } catch (InterruptedException ignored) {
                        interrupted = true;
                    }
                }
            }
            try {
                retryFailedWritesSynchronously();
            } finally {
                if (interrupted) {
                    MasuCraftFixes.LOGGER.warn(
                            "Interrupted while waiting for Building Gadgets async writes to flush; waited for completion");
                    Thread.currentThread().interrupt();
                }
            }
        }

        private void retryFailedWritesSynchronously() {
            Deque<FailedWrite<D, P>> toRetry = new ArrayDeque<>();
            synchronized (lock) {
                while (!failedWrites.isEmpty()) {
                    toRetry.add(failedWrites.poll());
                }
            }
            for (FailedWrite<D, P> failed : toRetry) {
                syncFallbackWrites.incrementAndGet();
                long start = System.nanoTime();
                try {
                    long bytes = writer.write(failed.path, failed.payload);
                    lastWriteNanos.set(System.nanoTime() - start);
                    lastFileBytes.set(bytes);
                    completedWrites.incrementAndGet();
                } catch (IOException | RuntimeException retryFailure) {
                    failedWriteCount.incrementAndGet();
                    failureLogger.log(failed.path, retryFailure);
                    dirtyMarker.markDirty(failed.owner);
                }
            }
        }

        private void ensureWorkerStartedLocked() {
            if (workerRunning) {
                return;
            }
            workerRunning = true;
            workerThread = new Thread(this::runLoop, threadName);
            workerThread.setDaemon(true);
            workerThread.start();
        }

        private void runLoop() {
            try {
                while (true) {
                    PendingWrite<D, P> next;
                    synchronized (lock) {
                        if (pendingByPath.isEmpty()) {
                            inFlightPath = null;
                            workerRunning = false;
                            lock.notifyAll();
                            return;
                        }
                        Map.Entry<Path, PendingWrite<D, P>> first = pendingByPath.entrySet().iterator().next();
                        next = first.getValue();
                        pendingByPath.remove(first.getKey());
                        inFlightPath = next.path;
                    }
                    long start = System.nanoTime();
                    try {
                        long bytes = writer.write(next.path, next.payload);
                        lastWriteNanos.set(System.nanoTime() - start);
                        lastFileBytes.set(bytes);
                        completedWrites.incrementAndGet();
                    } catch (Throwable failure) {
                        failureLogger.log(next.path, failure);
                        synchronized (lock) {
                            if (!pendingByPath.containsKey(next.path)) {
                                failedWrites.add(new FailedWrite<>(next.path, next.owner, next.payload));
                            }
                            failedWriteCount.incrementAndGet();
                        }
                        if (failure instanceof Error error) {
                            throw error;
                        }
                    } finally {
                        synchronized (lock) {
                            inFlightPath = null;
                            lock.notifyAll();
                        }
                    }
                }
            } finally {
                synchronized (lock) {
                    inFlightPath = null;
                    workerRunning = false;
                    lock.notifyAll();
                }
            }
        }

        long queuedWrites() {
            return queuedWrites.get();
        }

        long coalescedWrites() {
            return coalescedWrites.get();
        }

        long completedWrites() {
            return completedWrites.get();
        }

        long failedWrites() {
            return failedWriteCount.get();
        }

        long syncFallbackWrites() {
            return syncFallbackWrites.get();
        }

        long skippedCleanSaves() {
            return skippedCleanSaves.get();
        }

        String statusSummary() {
            double serializeMs = lastSerializeNanos.get() / 1_000_000.0;
            double writeMs = lastWriteNanos.get() / 1_000_000.0;
            double fileMiB = lastFileBytes.get() / (1024.0 * 1024.0);
            int pending;
            boolean active;
            synchronized (lock) {
                pending = pendingByPath.size();
                active = inFlightPath != null;
            }
            return String.format(
                    "Building Gadgets async save: queued=%d coalesced=%d completed=%d failed=%d syncFallback=%d skippedClean=%d pending=%d active=%s lastSerialize=%.2fms lastWrite=%.2fms lastSize=%.2fMiB",
                    queuedWrites.get(),
                    coalescedWrites.get(),
                    completedWrites.get(),
                    failedWriteCount.get(),
                    syncFallbackWrites.get(),
                    skippedCleanSaves.get(),
                    pending,
                    active,
                    serializeMs,
                    writeMs,
                    fileMiB);
        }

        private record PendingWrite<D, P>(Path path, D owner, P payload) {
        }

        private record FailedWrite<D, P>(Path path, D owner, P payload) {
        }
    }
}
