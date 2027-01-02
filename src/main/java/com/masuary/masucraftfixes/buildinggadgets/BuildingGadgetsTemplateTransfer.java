package com.masuary.masucraftfixes.buildinggadgets;

import com.direwolf20.buildinggadgets.common.network.PacketHandler;
import com.direwolf20.buildinggadgets.common.network.packets.SplitPacketUpdateTemplate;
import com.direwolf20.buildinggadgets.common.tainted.save.SaveManager;
import com.direwolf20.buildinggadgets.common.tainted.save.TemplateSave;
import com.direwolf20.buildinggadgets.common.tainted.save.TimedDataSave;
import com.direwolf20.buildinggadgets.common.tainted.template.Template;
import com.direwolf20.buildinggadgets.common.tainted.template.TemplateIO;
import com.direwolf20.buildinggadgets.common.util.exceptions.TemplateWriteException;
import com.masuary.masucraftfixes.MasuCraftFixes;
import com.masuary.masucraftfixes.mixin.buildinggadgets.TemplateInfoAccessor;
import com.masuary.masucraftfixes.mixin.buildinggadgets.TimedDataSaveAccessor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import javax.annotation.Nullable;
import java.io.ByteArrayOutputStream;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

public final class BuildingGadgetsTemplateTransfer {

    static final int MAX_CACHE_ENTRIES = 8;
    static final int MAX_CACHE_TOTAL_BYTES = 4 * 1024 * 1024;
    static final int MAX_CACHE_ENTRY_BYTES = 2 * 1024 * 1024;
    static final int MAX_IN_FLIGHT_REQUESTS = 32;
    static final int MAX_IN_FLIGHT_PER_PLAYER = 8;

    private static volatile Template emptyTemplate;
    private static volatile byte[] emptyTemplatePayload;

    private static final ExecutorService ENCODE_EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "MasuCraftFixes-BuildingGadgetsNet");
        thread.setDaemon(true);
        return thread;
    });

    private static final TransferCoordinator<Template> COORDINATOR = new TransferCoordinator<>(
            ENCODE_EXECUTOR,
            BuildingGadgetsTemplateTransfer::encodeTemplate,
            MAX_CACHE_ENTRIES,
            MAX_CACHE_TOTAL_BYTES,
            MAX_CACHE_ENTRY_BYTES,
            MAX_IN_FLIGHT_REQUESTS,
            MAX_IN_FLIGHT_PER_PLAYER,
            (templateId, failure) -> MasuCraftFixes.LOGGER.error(
                    "Could not encode Building Gadgets template {}", templateId, failure));

    private BuildingGadgetsTemplateTransfer() {
    }

    public static void handleRequest(ServerPlayer sender, UUID templateId) {
        handleRequestInternal(sender, templateId, 1);
    }

    private static void handleRequestInternal(ServerPlayer sender, UUID templateId, int staleRetriesLeft) {
        MinecraftServer server = sender.getServer();
        if (server == null || !server.isRunning() || server.isStopped() || sender.hasDisconnected()) {
            return;
        }
        TemplateSave save = SaveManager.INSTANCE.getTemplateSave();
        if (save == null) {
            return;
        }
        Template template = lookupExistingTemplate(save, templateId);
        if (template == null) {
            replyEmptyTemplate(sender, templateId);
            return;
        }
        UUID playerId = sender.getUUID();
        WeakReference<ServerGamePacketListenerImpl> connectionRef = new WeakReference<>(sender.connection);
        COORDINATOR.request(
                playerId,
                templateId,
                template,
                server,
                payload -> {
                    ServerGamePacketListenerImpl expectedConnection = connectionRef.get();
                    if (expectedConnection == null || !server.isRunning() || server.isStopped()) {
                        return;
                    }
                    ServerPlayer current = server.getPlayerList().getPlayer(playerId);
                    if (current == null || current.connection != expectedConnection || current.hasDisconnected()) {
                        return;
                    }
                    TemplateSave currentSave = SaveManager.INSTANCE.getTemplateSave();
                    if (currentSave == null) {
                        return;
                    }
                    Template currentTemplate = lookupExistingTemplate(currentSave, templateId);
                    if (currentTemplate != template) {
                        if (currentTemplate != null && staleRetriesLeft > 0) {
                            handleRequestInternal(current, templateId, staleRetriesLeft - 1);
                        }
                        return;
                    }
                    sendPreEncoded(current, templateId, template, payload);
                });
    }

    public static void clearOnServerStop() {
        COORDINATOR.clear();
    }

    public static final class ServerStopListener {
        @SubscribeEvent
        public void onServerStopped(ServerStoppedEvent event) {
            clearOnServerStop();
        }
    }

    public static String statusSummary() {
        return COORDINATOR.statusSummary();
    }

    @Nullable
    private static Template lookupExistingTemplate(TemplateSave save, UUID templateId) {
        @SuppressWarnings("unchecked")
        TimedDataSaveAccessor<TimedDataSave.TimedValue> accessor =
                (TimedDataSaveAccessor<TimedDataSave.TimedValue>) (Object) save;
        TimedDataSave.TimedValue existing = accessor.masucraftfixes$getIdToValue().get(templateId);
        if (existing == null) {
            return null;
        }
        return ((TemplateInfoAccessor) existing).masucraftfixes$getTemplate();
    }

    private static void replyEmptyTemplate(ServerPlayer player, UUID templateId) {
        byte[] payload = emptyTemplatePayload;
        Template template = emptyTemplate;
        if (payload == null || template == null) {
            try {
                template = new Template().normalize();
                payload = encodeTemplate(template);
                emptyTemplate = template;
                emptyTemplatePayload = payload;
            } catch (TemplateWriteException failure) {
                MasuCraftFixes.LOGGER.error("Could not encode empty Building Gadgets template {}", templateId, failure);
                return;
            }
        }
        sendPreEncoded(player, templateId, template, payload);
    }

    private static void sendPreEncoded(ServerPlayer player, UUID templateId, Template template, byte[] payload) {
        SplitPacketUpdateTemplate packet = new SplitPacketUpdateTemplate(templateId, template);
        ((PreEncodedTemplatePacket) (Object) packet).masucraftfixes$setPreEncodedPayload(payload);
        PacketHandler.getSplitManager().sendTo(packet, player);
    }

    private static byte[] encodeTemplate(Template template) throws TemplateWriteException {
        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        TemplateIO.writeTemplate(template, stream);
        return stream.toByteArray();
    }

    @FunctionalInterface
    interface TemplateEncoder<T> {
        byte[] encode(T template) throws Exception;
    }

    @FunctionalInterface
    interface EncodeFailureLogger {
        void log(UUID templateId, Throwable failure);
    }

    enum DispatchResult {
        CACHE_HIT,
        QUEUED,
        DEDUPED,
        DROPPED_BUSY
    }

    static final class TransferCoordinator<T> {

        private final Object lock = new Object();
        private final Executor encoderExecutor;
        private final TemplateEncoder<T> encoder;
        private final int maxCacheEntries;
        private final int maxCacheTotalBytes;
        private final int maxCacheEntryBytes;
        private final int maxInFlight;
        private final int maxInFlightPerPlayer;
        private final EncodeFailureLogger failureLogger;

        private final LinkedHashMap<UUID, CacheEntry<T>> cache = new LinkedHashMap<>(16, 0.75f, true);
        private int cachedBytes;
        private final Map<RequestKey, InFlightEntry<T>> inFlightRequests = new HashMap<>();
        private final Map<UUID, Integer> inFlightPerPlayer = new HashMap<>();
        private int inFlightCount;
        private long clearGeneration;

        private final AtomicLong cacheHits = new AtomicLong();
        private final AtomicLong cacheMisses = new AtomicLong();
        private final AtomicLong queuedEncodes = new AtomicLong();
        private final AtomicLong completedEncodes = new AtomicLong();
        private final AtomicLong dedupedRequests = new AtomicLong();
        private final AtomicLong droppedBusyRequests = new AtomicLong();
        private final AtomicLong failedEncodes = new AtomicLong();
        private final AtomicLong lastEncodeNanos = new AtomicLong();

        TransferCoordinator(
                Executor encoderExecutor,
                TemplateEncoder<T> encoder,
                int maxCacheEntries,
                int maxCacheTotalBytes,
                int maxCacheEntryBytes,
                int maxInFlight,
                int maxInFlightPerPlayer,
                EncodeFailureLogger failureLogger) {
            this.encoderExecutor = Objects.requireNonNull(encoderExecutor);
            this.encoder = Objects.requireNonNull(encoder);
            this.maxCacheEntries = maxCacheEntries;
            this.maxCacheTotalBytes = maxCacheTotalBytes;
            this.maxCacheEntryBytes = maxCacheEntryBytes;
            this.maxInFlight = maxInFlight;
            this.maxInFlightPerPlayer = maxInFlightPerPlayer;
            this.failureLogger = Objects.requireNonNull(failureLogger);
        }

        DispatchResult request(
                UUID playerId,
                UUID templateId,
                T template,
                Executor mainThreadExecutor,
                Consumer<byte[]> onReady) {
            byte[] hit = getCached(templateId, template);
            if (hit != null) {
                cacheHits.incrementAndGet();
                onReady.accept(hit);
                return DispatchResult.CACHE_HIT;
            }
            RequestKey requestKey = new RequestKey(playerId, templateId);
            InFlightEntry<T> entry = new InFlightEntry<>(new WeakReference<>(template));
            long startGeneration;
            synchronized (lock) {
                InFlightEntry<T> existing = inFlightRequests.get(requestKey);
                if (existing != null && existing.templateRef.get() == template) {
                    dedupedRequests.incrementAndGet();
                    return DispatchResult.DEDUPED;
                }
                int playerInFlight = inFlightPerPlayer.getOrDefault(playerId, 0);
                if (playerInFlight >= maxInFlightPerPlayer || inFlightCount >= maxInFlight) {
                    droppedBusyRequests.incrementAndGet();
                    return DispatchResult.DROPPED_BUSY;
                }
                inFlightRequests.put(requestKey, entry);
                inFlightPerPlayer.put(playerId, playerInFlight + 1);
                inFlightCount++;
                startGeneration = clearGeneration;
            }
            cacheMisses.incrementAndGet();
            queuedEncodes.incrementAndGet();
            try {
                encoderExecutor.execute(() -> {
                    try {
                        byte[] encoded = getCached(templateId, template);
                        if (encoded == null) {
                            long start = System.nanoTime();
                            encoded = encoder.encode(template);
                            lastEncodeNanos.set(System.nanoTime() - start);
                            putCached(templateId, template, encoded, startGeneration);
                            completedEncodes.incrementAndGet();
                        }
                        byte[] readyPayload = encoded;
                        mainThreadExecutor.execute(() -> onReady.accept(readyPayload));
                    } catch (Exception failure) {
                        failedEncodes.incrementAndGet();
                        failureLogger.log(templateId, failure);
                    } finally {
                        releaseInFlightLocked(playerId, requestKey, entry);
                    }
                });
            } catch (RuntimeException submitFailure) {
                releaseInFlightLocked(playerId, requestKey, entry);
                throw submitFailure;
            }
            return DispatchResult.QUEUED;
        }

        private void releaseInFlightLocked(UUID playerId, RequestKey requestKey, InFlightEntry<T> entry) {
            synchronized (lock) {
                if (inFlightRequests.get(requestKey) == entry) {
                    inFlightRequests.remove(requestKey);
                }
                Integer remaining = inFlightPerPlayer.get(playerId);
                if (remaining != null) {
                    if (remaining <= 1) {
                        inFlightPerPlayer.remove(playerId);
                    } else {
                        inFlightPerPlayer.put(playerId, remaining - 1);
                    }
                }
                inFlightCount--;
            }
        }

        void clear() {
            synchronized (lock) {
                clearGeneration++;
                cache.clear();
                cachedBytes = 0;
                inFlightRequests.clear();
            }
        }

        @Nullable
        private byte[] getCached(UUID templateId, T template) {
            synchronized (lock) {
                CacheEntry<T> entry = cache.get(templateId);
                if (entry == null) {
                    return null;
                }
                if (entry.templateRef.get() != template) {
                    cache.remove(templateId);
                    cachedBytes -= entry.payload.length;
                    return null;
                }
                return entry.payload;
            }
        }

        private void putCached(UUID templateId, T template, byte[] payload, long expectedGeneration) {
            if (payload.length > maxCacheEntryBytes) {
                return;
            }
            synchronized (lock) {
                if (clearGeneration != expectedGeneration) {
                    return;
                }
                CacheEntry<T> existing = cache.remove(templateId);
                if (existing != null) {
                    cachedBytes -= existing.payload.length;
                }
                while (!cache.isEmpty()
                        && (cache.size() >= maxCacheEntries || cachedBytes + payload.length > maxCacheTotalBytes)) {
                    Iterator<Map.Entry<UUID, CacheEntry<T>>> iterator = cache.entrySet().iterator();
                    Map.Entry<UUID, CacheEntry<T>> eldest = iterator.next();
                    cachedBytes -= eldest.getValue().payload.length;
                    iterator.remove();
                }
                cache.put(templateId, new CacheEntry<>(new WeakReference<>(template), payload));
                cachedBytes += payload.length;
            }
        }

        int cacheSize() {
            synchronized (lock) {
                return cache.size();
            }
        }

        int cachedBytes() {
            synchronized (lock) {
                return cachedBytes;
            }
        }

        int inFlightCount() {
            synchronized (lock) {
                return inFlightCount;
            }
        }

        int inFlightCountForPlayer(UUID playerId) {
            synchronized (lock) {
                return inFlightPerPlayer.getOrDefault(playerId, 0);
            }
        }

        long cacheHits() {
            return cacheHits.get();
        }

        long cacheMisses() {
            return cacheMisses.get();
        }

        long dedupedRequests() {
            return dedupedRequests.get();
        }

        long droppedBusyRequests() {
            return droppedBusyRequests.get();
        }

        long failedEncodes() {
            return failedEncodes.get();
        }

        String statusSummary() {
            double encodeMs = lastEncodeNanos.get() / 1_000_000.0;
            int entries;
            int bytes;
            int inFlight;
            synchronized (lock) {
                entries = cache.size();
                bytes = cachedBytes;
                inFlight = inFlightCount;
            }
            return String.format(
                    "Building Gadgets template transfer: hits=%d misses=%d encoded=%d deduped=%d droppedBusy=%d failed=%d cacheEntries=%d/%d cacheBytes=%d/%d inFlight=%d/%d lastEncode=%.2fms",
                    cacheHits.get(),
                    cacheMisses.get(),
                    completedEncodes.get(),
                    dedupedRequests.get(),
                    droppedBusyRequests.get(),
                    failedEncodes.get(),
                    entries,
                    maxCacheEntries,
                    bytes,
                    maxCacheTotalBytes,
                    inFlight,
                    maxInFlight,
                    encodeMs);
        }

        private record CacheEntry<T>(WeakReference<T> templateRef, byte[] payload) {
        }

        private record InFlightEntry<T>(WeakReference<T> templateRef) {
        }

        private record RequestKey(UUID playerId, UUID templateId) {
        }
    }
}
