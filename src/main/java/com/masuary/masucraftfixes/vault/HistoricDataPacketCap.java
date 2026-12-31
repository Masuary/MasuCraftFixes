package com.masuary.masucraftfixes.vault;

import iskallia.vault.core.vault.stat.VaultSnapshot;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.Deflater;

public final class HistoricDataPacketCap {

    static final int MAX_UNCOMPRESSED_BYTES = 8_300_000;
    static final int MAX_COMPRESSED_BYTES = 1_900_000;
    static final int COMPRESSION_CHECK_THRESHOLD_BYTES = 1_850_000;

    private static final int SCRATCH_BUFFER_SIZE = 16_384;
    private static final int ENVELOPE_OVERHEAD_BYTES = 75;
    private static final Logger LOGGER = LogManager.getLogger();
    private static final AtomicLong TRIMMED_PACKETS = new AtomicLong();

    public record Selection(List<long[]> accepted, int uncompressedBytes, int estimatedCompressedBytes, boolean trimmed) {
    }

    private HistoricDataPacketCap() {
    }

    public static void encodeSnapshotsBounded(List<VaultSnapshot> snapshots, FriendlyByteBuf buffer) {
        List<long[]> caches = new ArrayList<>(snapshots == null ? 0 : snapshots.size());
        if (snapshots != null) {
            for (VaultSnapshot snapshot : snapshots) {
                if (snapshot == null) {
                    continue;
                }
                long[] cache = snapshot.getCache();
                if (cache != null) {
                    caches.add(cache);
                }
            }
        }
        boolean compressionEnabled = isCompressionEnabled();
        Selection selection = selectFittedCaches(caches, compressionEnabled, buffer.writerIndex() + 28);
        if (selection.trimmed()) {
            TRIMMED_PACKETS.incrementAndGet();
            LOGGER.warn("Trimmed VaultPlayerHistoricDataMessage from {} to {} snapshots (uncompressed={} B, compressed~={} B, compression={}) to fit the 2 MiB - 1 network frame limit",
                    caches.size(),
                    selection.accepted().size(),
                    selection.uncompressedBytes(),
                    selection.estimatedCompressedBytes(),
                    compressionEnabled);
        }
        buffer.writeInt(selection.accepted().size());
        for (long[] cache : selection.accepted()) {
            buffer.writeLongArray(cache);
        }
    }

    public static Selection selectFittedCaches(List<long[]> caches, boolean compressionEnabled) {
        return selectFittedCaches(caches, compressionEnabled, ENVELOPE_OVERHEAD_BYTES);
    }

    public static Selection selectFittedCaches(List<long[]> caches, boolean compressionEnabled, int initialOverheadBytes) {
        int startBytes = Math.max(4, initialOverheadBytes);
        if (caches == null || caches.isEmpty()) {
            return new Selection(List.of(), startBytes, 0, false);
        }
        long uncompressedLimit = compressionEnabled ? MAX_UNCOMPRESSED_BYTES : MAX_COMPRESSED_BYTES;
        long uncompressedBytes = startBytes;
        List<long[]> accepted = new ArrayList<>();
        Deflater deflater = null;
        byte[] encodeScratch = null;
        byte[] deflateScratch = null;
        int acceptedCompressedBytes = 0;
        int runningCompressedBytes = 0;
        boolean trimmed = false;

        try {
            for (long[] cache : caches) {
                if (cache == null) {
                    continue;
                }
                long entryBytes = encodedLongArrayBytes(cache.length);
                if (uncompressedBytes + entryBytes > uncompressedLimit) {
                    trimmed = true;
                    break;
                }
                if (compressionEnabled && uncompressedBytes + entryBytes > COMPRESSION_CHECK_THRESHOLD_BYTES) {
                    if (deflater == null) {
                        deflater = new Deflater(Deflater.DEFAULT_COMPRESSION);
                        encodeScratch = new byte[SCRATCH_BUFFER_SIZE];
                        deflateScratch = new byte[SCRATCH_BUFFER_SIZE];
                        for (long[] existing : accepted) {
                            runningCompressedBytes += feedLongArray(deflater, existing, encodeScratch, deflateScratch, Deflater.NO_FLUSH);
                        }
                    }
                    runningCompressedBytes += feedLongArray(deflater, cache, encodeScratch, deflateScratch, Deflater.SYNC_FLUSH);
                    if (runningCompressedBytes > MAX_COMPRESSED_BYTES) {
                        trimmed = true;
                        break;
                    }
                    acceptedCompressedBytes = runningCompressedBytes;
                }
                accepted.add(cache);
                uncompressedBytes += entryBytes;
            }
        } finally {
            if (deflater != null) {
                deflater.end();
            }
        }
        return new Selection(accepted, (int) Math.min(uncompressedBytes, Integer.MAX_VALUE), acceptedCompressedBytes, trimmed);
    }

    public static long trimmedPacketsSinceStart() {
        return TRIMMED_PACKETS.get();
    }

    static long encodedLongArrayBytes(int length) {
        return varIntSize(length) + (long) length * Long.BYTES;
    }

    static int varIntSize(int value) {
        for (int bytes = 1; bytes < 5; bytes++) {
            if ((value & (-1 << (bytes * 7))) == 0) {
                return bytes;
            }
        }
        return 5;
    }

    static byte[] encodeLongArrayWireBytes(long[] values) {
        int headerLength = varIntSize(values.length);
        byte[] out = new byte[headerLength + values.length * Long.BYTES];
        int offset = writeVarInt(out, 0, values.length);
        for (long value : values) {
            offset = writeLongBigEndian(out, offset, value);
        }
        return out;
    }

    private static int feedLongArray(
            Deflater deflater,
            long[] values,
            byte[] encodeScratch,
            byte[] deflateScratch,
            int flushMode) {
        int producedTotal = 0;
        int offset = writeVarInt(encodeScratch, 0, values.length);
        for (int index = 0; index < values.length; index++) {
            if (offset + Long.BYTES > encodeScratch.length) {
                producedTotal += deflateChunk(deflater, encodeScratch, offset, deflateScratch, Deflater.NO_FLUSH);
                offset = 0;
            }
            offset = writeLongBigEndian(encodeScratch, offset, values[index]);
        }
        producedTotal += deflateChunk(deflater, encodeScratch, offset, deflateScratch, flushMode);
        return producedTotal;
    }

    private static int deflateChunk(Deflater deflater, byte[] input, int length, byte[] deflateScratch, int flushMode) {
        deflater.setInput(input, 0, length);
        int producedTotal = 0;
        while (true) {
            int produced = deflater.deflate(deflateScratch, 0, deflateScratch.length, flushMode);
            producedTotal += produced;
            if (produced < deflateScratch.length && (flushMode != Deflater.NO_FLUSH || deflater.needsInput())) {
                break;
            }
        }
        return producedTotal;
    }

    private static int writeVarInt(byte[] target, int offset, int value) {
        int remaining = value;
        while ((remaining & -128) != 0) {
            target[offset++] = (byte) ((remaining & 127) | 128);
            remaining >>>= 7;
        }
        target[offset++] = (byte) remaining;
        return offset;
    }

    private static int writeLongBigEndian(byte[] target, int offset, long value) {
        target[offset++] = (byte) (value >>> 56);
        target[offset++] = (byte) (value >>> 48);
        target[offset++] = (byte) (value >>> 40);
        target[offset++] = (byte) (value >>> 32);
        target[offset++] = (byte) (value >>> 24);
        target[offset++] = (byte) (value >>> 16);
        target[offset++] = (byte) (value >>> 8);
        target[offset++] = (byte) value;
        return offset;
    }

    private static boolean isCompressionEnabled() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server == null || server.getCompressionThreshold() >= 0;
    }
}
