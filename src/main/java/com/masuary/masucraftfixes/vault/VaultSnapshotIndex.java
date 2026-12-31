package com.masuary.masucraftfixes.vault;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface VaultSnapshotIndex {
    List<UUID> masucraftfixes$findVaultIdsByTimestamp(long timestamp);

    List<UUID> masucraftfixes$findZeroTimestampVaultIds(Set<UUID> vaultIds);

    List<Long> masucraftfixes$findSortedTimestamps(Set<UUID> vaultIds);

    int masucraftfixes$referenceCount();
}
