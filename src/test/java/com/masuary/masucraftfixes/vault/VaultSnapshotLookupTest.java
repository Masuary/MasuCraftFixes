package com.masuary.masucraftfixes.vault;

import org.junit.jupiter.api.Test;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VaultSnapshotLookupTest {

    private record FakeSnapshot(UUID vaultId, long timestamp, Set<UUID> players) {
    }

    @Test
    void exactTimestampMatchLoadsOnlyMatchingVaultAndSkipsZeroFallback() {
        UUID player = UUID.randomUUID();
        UUID vaultId = UUID.randomUUID();
        FakeSnapshot expected = new FakeSnapshot(vaultId, 1700000100L, Set.of(player));
        List<UUID> loaded = new ArrayList<>();
        AtomicBoolean fallbackCalled = new AtomicBoolean();

        FakeSnapshot found = VaultSnapshotLookup.resolveSnapshotForOpen(
                1700000100L,
                List.of(vaultId),
                () -> {
                    fallbackCalled.set(true);
                    return List.of();
                },
                id -> {
                    loaded.add(id);
                    return Map.of(vaultId, expected).get(id);
                },
                snapshot -> snapshot.players().contains(player),
                FakeSnapshot::timestamp
        );

        assertSame(expected, found);
        assertEquals(List.of(vaultId), loaded);
        assertFalse(fallbackCalled.get());
    }

    @Test
    void sameSecondCollisionReturnsSnapshotContainingTargetPlayer() {
        UUID otherPlayer = UUID.randomUUID();
        UUID targetPlayer = UUID.randomUUID();
        UUID firstVault = UUID.randomUUID();
        UUID secondVault = UUID.randomUUID();
        FakeSnapshot first = new FakeSnapshot(firstVault, 1700000200L, Set.of(otherPlayer));
        FakeSnapshot second = new FakeSnapshot(secondVault, 1700000200L, Set.of(targetPlayer));
        Map<UUID, FakeSnapshot> store = Map.of(firstVault, first, secondVault, second);
        List<UUID> loaded = new ArrayList<>();

        FakeSnapshot found = VaultSnapshotLookup.resolveSnapshotForOpen(
                1700000200L,
                List.of(firstVault, secondVault),
                List::of,
                id -> {
                    loaded.add(id);
                    return store.get(id);
                },
                snapshot -> snapshot.players().contains(targetPlayer),
                FakeSnapshot::timestamp
        );

        assertSame(second, found);
        assertEquals(List.of(firstVault, secondVault), loaded);
    }

    @Test
    void fallsBackToZeroTimestampPlayerVaultIdsWhenManifestTimestampMissing() {
        UUID player = UUID.randomUUID();
        UUID legacyVault = UUID.randomUUID();
        FakeSnapshot legacySnapshot = new FakeSnapshot(legacyVault, 1700000300L, Set.of(player));
        AtomicBoolean fallbackCalled = new AtomicBoolean();

        FakeSnapshot found = VaultSnapshotLookup.resolveSnapshotForOpen(
                1700000300L,
                List.of(),
                () -> {
                    fallbackCalled.set(true);
                    return List.of(legacyVault);
                },
                id -> id.equals(legacyVault) ? legacySnapshot : null,
                snapshot -> snapshot.players().contains(player),
                FakeSnapshot::timestamp
        );

        assertTrue(fallbackCalled.get());
        assertSame(legacySnapshot, found);
    }

    @Test
    void zeroTimestampRequestUsesOnlyZeroTimestampPlayerVaultIds() {
        UUID player = UUID.randomUUID();
        UUID ignoredMatch = UUID.randomUUID();
        UUID zeroVault = UUID.randomUUID();
        FakeSnapshot expected = new FakeSnapshot(zeroVault, 0L, Set.of(player));
        List<UUID> loaded = new ArrayList<>();

        FakeSnapshot found = VaultSnapshotLookup.resolveSnapshotForOpen(
                0L,
                List.of(ignoredMatch),
                () -> List.of(zeroVault),
                id -> {
                    loaded.add(id);
                    return id.equals(zeroVault) ? expected : null;
                },
                snapshot -> snapshot.players().contains(player),
                FakeSnapshot::timestamp
        );

        assertSame(expected, found);
        assertEquals(List.of(zeroVault), loaded);
    }

    @Test
    void returnsNullWhenNoCandidateMatchesTimestampAndPlayer() {
        UUID player = UUID.randomUUID();
        UUID wrongPlayerVault = UUID.randomUUID();
        UUID wrongTimestampVault = UUID.randomUUID();
        Map<UUID, FakeSnapshot> store = Map.of(
                wrongPlayerVault, new FakeSnapshot(wrongPlayerVault, 1700000400L, Set.of(UUID.randomUUID())),
                wrongTimestampVault, new FakeSnapshot(wrongTimestampVault, 1700000401L, Set.of(player))
        );

        FakeSnapshot found = VaultSnapshotLookup.resolveSnapshotForOpen(
                1700000400L,
                List.of(wrongPlayerVault),
                () -> List.of(wrongTimestampVault),
                store::get,
                snapshot -> snapshot.players().contains(player),
                FakeSnapshot::timestamp
        );

        assertNull(found);
    }

    @Test
    void listFormattingAndOpenCommandMatchVanillaFormat() {
        long timestamp = 1735600000L;
        SimpleDateFormat format = new SimpleDateFormat();
        String expected = format.format(new Date(timestamp * 1000L)) + " (" + timestamp + ")";

        assertEquals(expected, VaultSnapshotLookup.formatListEntryText(format, timestamp));
        assertEquals("/the_vault open_snapshot open 1735600000 Masuary",
                VaultSnapshotLookup.openCommandFor(timestamp, "Masuary"));
    }

    @Test
    void describeExternalCallerSkipsVaultSnapshotsAndLookupFrames() {
        String caller = StackWalker.getInstance().walk(VaultSnapshotLookup::describeExternalCaller);

        assertTrue(caller.startsWith(VaultSnapshotLookupTest.class.getName() + "#describeExternalCallerSkipsVaultSnapshotsAndLookupFrames:"), caller);
    }
}
