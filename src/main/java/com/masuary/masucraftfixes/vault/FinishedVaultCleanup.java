package com.masuary.masucraftfixes.vault;

import com.masuary.masucraftfixes.MasuCraftFixes;
import iskallia.vault.core.vault.Vault;
import iskallia.vault.core.world.storage.VirtualWorld;
import iskallia.vault.world.data.ServerVaults;

/**
 * Ensures any {@link Vault} removed from {@link ServerVaults} after being marked {@link Vault#FINISHED} has its
 * server event listeners released and its {@link VirtualWorld} marked for deletion.
 *
 * <p>Upstream {@code RebirthObjective.tickTrialEndTeleport} skips offline runners in {@code sendRunnerHome} yet still
 * sets {@code Vault.FINISHED}, so {@code ClassicListenersLogic} never runs {@code markForDeletion()} or
 * {@code releaseServer()}. Without this cleanup, the finished vault keeps ticking on {@code CommonEvents.SERVER_TICK}
 * and {@code ArenaEntry.pullRunnersIn} pulls that player back into the dead vault dimension every 40 ticks.
 */
public final class FinishedVaultCleanup {

    private static int zombieVaultsCleanedSinceStart;

    private FinishedVaultCleanup() {
    }

    public static int zombieVaultsCleanedSinceStart() {
        return zombieVaultsCleanedSinceStart;
    }

    static boolean shouldCleanWorld(boolean vaultFinished, boolean worldPresent, boolean worldAlreadyMarkedForDeletion) {
        return vaultFinished && worldPresent && !worldAlreadyMarkedForDeletion;
    }

    public static void releaseAndMarkWorldForDeletion(Vault vault) {
        if (vault == null || !vault.has(Vault.FINISHED)) {
            return;
        }
        VirtualWorld world = ServerVaults.getWorld(vault).orElse(null);
        boolean worldWasUnreleased = shouldCleanWorld(
                true, world != null, world != null && world.isMarkedForDeletion());
        vault.releaseServer();
        if (worldWasUnreleased) {
            world.markForDeletion();
            zombieVaultsCleanedSinceStart++;
            MasuCraftFixes.LOGGER.info("Released finished vault {} and marked its VirtualWorld for deletion",
                    vault.get(Vault.ID));
        }
    }
}
