package com.masuary.masucraftfixes.vault;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.zip.Deflater;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HistoricDataPacketCapTest {

    private static final int VARINT_FRAME_LIMIT = 2_097_151;

    @Test
    void acceptsAllSnapshotsBelowCompressionCheckThresholdWithoutDeflating() {
        List<long[]> caches = List.of(new long[10_000], new long[20_000]);

        HistoricDataPacketCap.Selection selection = HistoricDataPacketCap.selectFittedCaches(caches, true);

        assertEquals(2, selection.accepted().size());
        assertEquals(0, selection.estimatedCompressedBytes());
        assertFalse(selection.trimmed());
    }

    @Test
    void capsHighlyCompressibleSnapshotsAtUncompressedLimit() {
        List<long[]> caches = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            caches.add(new long[250_000]);
        }

        HistoricDataPacketCap.Selection selection = HistoricDataPacketCap.selectFittedCaches(caches, true);

        assertTrue(selection.trimmed());
        assertTrue(selection.uncompressedBytes() <= HistoricDataPacketCap.MAX_UNCOMPRESSED_BYTES);
        assertEquals(4, selection.accepted().size());
    }

    @Test
    void trimsPoorlyCompressibleSnapshotsToStayUnderTwoMiBWireLimit() {
        Random random = new Random(42L);
        List<long[]> caches = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            long[] data = new long[25_000];
            for (int j = 0; j < data.length; j++) {
                data[j] = random.nextLong();
            }
            caches.add(data);
        }

        HistoricDataPacketCap.Selection selection = HistoricDataPacketCap.selectFittedCaches(caches, true);

        assertTrue(selection.trimmed());
        assertFalse(selection.accepted().isEmpty());
        assertTrue(selection.accepted().size() < caches.size());
        int fullCompressed = compressWirePayload(selection.accepted());
        assertTrue(fullCompressed < VARINT_FRAME_LIMIT, "compressed=" + fullCompressed);
    }

    @Test
    void capsAtCompressedLimitWhenCompressionDisabled() {
        List<long[]> caches = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            caches.add(new long[50_000]);
        }

        HistoricDataPacketCap.Selection selection = HistoricDataPacketCap.selectFittedCaches(caches, false);

        assertTrue(selection.trimmed());
        assertTrue(selection.uncompressedBytes() <= HistoricDataPacketCap.MAX_COMPRESSED_BYTES);
        assertEquals(4, selection.accepted().size());
    }

    @Test
    void dropsSingleIncompressibleSnapshotExceedingFrameLimit() {
        Random random = new Random(7L);
        long[] huge = new long[300_000];
        for (int i = 0; i < huge.length; i++) {
            huge[i] = random.nextLong();
        }
        List<long[]> caches = new ArrayList<>();
        caches.add(huge);

        HistoricDataPacketCap.Selection selection = HistoricDataPacketCap.selectFittedCaches(caches, true);

        assertTrue(selection.trimmed());
        assertTrue(selection.accepted().isEmpty());
    }

    @Test
    void skipsNullArraysCleanly() {
        List<long[]> caches = Arrays.asList(null, new long[10], null);

        HistoricDataPacketCap.Selection selection = HistoricDataPacketCap.selectFittedCaches(caches, true);

        assertEquals(1, selection.accepted().size());
        assertFalse(selection.trimmed());
    }

    private static int compressWirePayload(List<long[]> accepted) {
        Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION);
        try {
            ByteArrayOutputStream raw = new ByteArrayOutputStream();
            raw.write(0);
            raw.write(0);
            raw.write(0);
            raw.write(accepted.size());
            for (long[] entry : accepted) {
                raw.writeBytes(HistoricDataPacketCap.encodeLongArrayWireBytes(entry));
            }
            deflater.setInput(raw.toByteArray());
            deflater.finish();
            byte[] scratch = new byte[16_384];
            int total = 0;
            while (!deflater.finished()) {
                total += deflater.deflate(scratch);
            }
            return total;
        } finally {
            deflater.end();
        }
    }
}
