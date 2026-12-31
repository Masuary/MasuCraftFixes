package com.masuary.masucraftfixes.mixin;

import com.masuary.masucraftfixes.vault.VaultSnapshotIndex;
import com.masuary.masucraftfixes.vault.VaultSnapshotLookup;
import iskallia.vault.world.data.VaultSnapshots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Mixin(value = VaultSnapshots.class, remap = false)
public abstract class VaultSnapshotsMixin implements VaultSnapshotIndex {

    @Shadow
    private List<VaultSnapshots.SnapshotReference> references;

    @Shadow
    private Map<UUID, VaultSnapshots.SnapshotReference> referenceByVault;

    @Shadow
    private Set<UUID> corruptedSnapshots;

    @Inject(method = "collectAll", at = @At("HEAD"))
    private void logUnexpectedCollectAll(CallbackInfoReturnable<List<?>> cir) {
        VaultSnapshotLookup.recordCollectAll(this.references == null ? 0 : this.references.size());
    }

    @Override
    public List<UUID> masucraftfixes$findVaultIdsByTimestamp(long timestamp) {
        if (this.references == null || this.references.isEmpty()) {
            return List.of();
        }
        List<UUID> matches = new ArrayList<>();
        for (int index = 0; index < this.references.size(); index++) {
            VaultSnapshots.SnapshotReference reference = this.references.get(index);
            if (reference == null || this.corruptedSnapshots.contains(reference.getFileId())) {
                continue;
            }
            if (reference.getTimestamp() == timestamp) {
                matches.add(reference.getVaultId());
            }
        }
        return matches;
    }

    @Override
    public List<UUID> masucraftfixes$findZeroTimestampVaultIds(Set<UUID> vaultIds) {
        if (vaultIds == null || vaultIds.isEmpty()) {
            return List.of();
        }
        List<UUID> matches = new ArrayList<>();
        for (UUID vaultId : vaultIds) {
            VaultSnapshots.SnapshotReference reference = this.referenceByVault.get(vaultId);
            if (reference == null || this.corruptedSnapshots.contains(reference.getFileId())) {
                continue;
            }
            if (reference.getTimestamp() == 0L) {
                matches.add(reference.getVaultId());
            }
        }
        return matches;
    }

    @Override
    public List<Long> masucraftfixes$findSortedTimestamps(Set<UUID> vaultIds) {
        if (vaultIds == null || vaultIds.isEmpty()) {
            return List.of();
        }
        List<Long> timestamps = new ArrayList<>();
        for (UUID vaultId : vaultIds) {
            VaultSnapshots.SnapshotReference reference = this.referenceByVault.get(vaultId);
            if (reference == null || this.corruptedSnapshots.contains(reference.getFileId())) {
                continue;
            }
            long timestamp = reference.getTimestamp();
            if (timestamp != 0L) {
                timestamps.add(timestamp);
            }
        }
        timestamps.sort(Comparator.reverseOrder());
        return timestamps;
    }

    @Override
    public int masucraftfixes$referenceCount() {
        return this.references == null ? 0 : this.references.size();
    }
}
