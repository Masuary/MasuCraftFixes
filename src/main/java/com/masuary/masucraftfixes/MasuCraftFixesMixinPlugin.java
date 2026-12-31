package com.masuary.masucraftfixes;

import com.masuary.masucraftfixes.refinedstorage.VaultIntegrationsChunkFixCheck;
import net.minecraftforge.fml.loading.LoadingModList;
import net.minecraftforge.fml.loading.moddiscovery.ModFileInfo;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * Applies the mixins for an optional mod only when that mod is installed, skips the Pickarang filter when MasuCrates
 * already carries one, and stops the boot when Vault Integrations' own Refined Storage chunk fix would collide with ours.
 */
public class MasuCraftFixesMixinPlugin implements IMixinConfigPlugin {

    private static final Logger LOGGER = LogManager.getLogger();

    private static final String ORECHID_IGNEM_MIXIN = "com.masuary.masucraftfixes.mixin.OrechidIgnemMixin";
    static final String DRIP_SPARK_MIXIN = "com.masuary.masucraftfixes.mixin.DripSparkMixin";
    static final String DRIP_SPARK_CLASS_FILE = "iskallia/vault/gear/drip/DripSpark.class";
    static final String PLAYER_CHARGE_MESSAGE_MIXIN = "com.masuary.masucraftfixes.mixin.ClientboundPlayerChargeMessageMixin";
    static final String PLAYER_CHARGE_MESSAGE_CLASS_FILE = "iskallia/vault/network/message/ClientboundPlayerChargeMessage.class";
    static final String SHELL_QUILLS_MESSAGE_MIXIN = "com.masuary.masucraftfixes.mixin.ShellQuillsMessageMixin";
    static final String SHELL_QUILLS_MESSAGE_CLASS_FILE = "iskallia/vault/network/message/ShellQuillsMessage.class";
    static final String VAULT_SNAPSHOTS_MIXIN = "com.masuary.masucraftfixes.mixin.VaultSnapshotsMixin";
    static final String OPEN_VAULT_SNAPSHOT_COMMAND_MIXIN = "com.masuary.masucraftfixes.mixin.OpenVaultSnapshotCommandMixin";
    static final String VAULT_SNAPSHOT_REFERENCE_CLASS_FILE = "iskallia/vault/world/data/VaultSnapshots$SnapshotReference.class";
    static final String PLAYER_VAULT_HISTORY_DATA_CLASS_FILE = "iskallia/vault/world/data/PlayerVaultHistoryData.class";
    static final String OPEN_VAULT_SNAPSHOT_COMMAND_CLASS_FILE = "iskallia/vault/command/OpenVaultSnapshotCommand.class";
    static final String VAULT_PLAYER_HISTORIC_DATA_MESSAGE_MIXIN = "com.masuary.masucraftfixes.mixin.VaultPlayerHistoricDataMessageMixin";
    static final String VAULT_PLAYER_HISTORIC_DATA_MESSAGE_CLASS_FILE = "iskallia/vault/network/message/VaultPlayerHistoricDataMessage$S2C.class";
    static final String VAULT_PLAYER_HISTORIC_DATA_CAREER_CLASS_FILE = "iskallia/vault/network/message/VaultPlayerHistoricDataMessage$Career.class";
    static final String DISCONNECT_MIXIN = "com.masuary.masucraftfixes.mixin.ServerGamePacketListenerImplMixin";
    static final String VAULT_SERVER_PLAY_NET_HANDLER_MIXIN = "iskallia/vault/mixin/MixinServerPlayNetHandler.class";
    static final String VAULT_DISCONNECT_REDIRECT_METHOD = "finishDisconnectWithoutWaitingOnTheMainThread";
    static final String PICKARANG_MIXIN = "com.masuary.masucraftfixes.mixin.PickarangMixin";
    static final String MASUCRATES_PICKARANG_MIXIN_CLASS_FILE = "com/masuary/masucrates/mixin/PickarangMixin.class";
    static final String REFINED_STORAGE_MIXIN_PACKAGE = "com.masuary.masucraftfixes.mixin.refinedstorage.";
    static final String NETWORK_LISTENER_MIXIN = REFINED_STORAGE_MIXIN_PACKAGE + "NetworkListenerMixin";
    static final String CASINOCRAFT_MIXIN_PACKAGE = "com.masuary.masucraftfixes.mixin.casinocraft.";
    static final String BUILDING_GADGETS_MIXIN_PACKAGE = "com.masuary.masucraftfixes.mixin.buildinggadgets.";
    static final List<String> BUILDING_GADGETS_REQUIRED_CLASS_FILES = List.of(
            "com/direwolf20/buildinggadgets/common/tainted/save/TemplateSave.class",
            "com/direwolf20/buildinggadgets/common/tainted/save/TimedDataSave.class",
            "com/direwolf20/buildinggadgets/common/tainted/save/TemplateSave$TemplateInfo.class",
            "com/direwolf20/buildinggadgets/common/network/packets/PacketRequestTemplate.class",
            "com/direwolf20/buildinggadgets/common/network/packets/SplitPacketUpdateTemplate.class"
    );

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (ORECHID_IGNEM_MIXIN.equals(mixinClassName)) {
            return isModLoaded("botania");
        }
        if (DRIP_SPARK_MIXIN.equals(mixinClassName)) {
            return vaultCarriesClass(DRIP_SPARK_CLASS_FILE);
        }
        if (PLAYER_CHARGE_MESSAGE_MIXIN.equals(mixinClassName)) {
            return vaultCarriesClass(PLAYER_CHARGE_MESSAGE_CLASS_FILE);
        }
        if (SHELL_QUILLS_MESSAGE_MIXIN.equals(mixinClassName)) {
            return vaultCarriesClass(SHELL_QUILLS_MESSAGE_CLASS_FILE);
        }
        if (VAULT_SNAPSHOTS_MIXIN.equals(mixinClassName) || OPEN_VAULT_SNAPSHOT_COMMAND_MIXIN.equals(mixinClassName)) {
            return vaultCarriesClass(VAULT_SNAPSHOT_REFERENCE_CLASS_FILE)
                    && vaultCarriesClass(PLAYER_VAULT_HISTORY_DATA_CLASS_FILE)
                    && vaultCarriesClass(OPEN_VAULT_SNAPSHOT_COMMAND_CLASS_FILE);
        }
        if (VAULT_PLAYER_HISTORIC_DATA_MESSAGE_MIXIN.equals(mixinClassName)) {
            return vaultCarriesClass(VAULT_PLAYER_HISTORIC_DATA_MESSAGE_CLASS_FILE)
                    && vaultCarriesClass(VAULT_PLAYER_HISTORIC_DATA_CAREER_CLASS_FILE);
        }
        if (DISCONNECT_MIXIN.equals(mixinClassName)) {
            return !vaultHandlesOffThreadDisconnect();
        }
        if (PICKARANG_MIXIN.equals(mixinClassName)) {
            return !masuCratesCarriesOwnPickarangMixin();
        }
        if (mixinClassName.startsWith(CASINOCRAFT_MIXIN_PACKAGE)) {
            return isModLoaded("casinocraft");
        }
        if (mixinClassName.startsWith(BUILDING_GADGETS_MIXIN_PACKAGE)) {
            return buildingGadgetsTargetsPresent();
        }
        if (mixinClassName.startsWith(REFINED_STORAGE_MIXIN_PACKAGE)) {
            if (!isModLoaded("refinedstorage")) {
                return false;
            }
            if (NETWORK_LISTENER_MIXIN.equals(mixinClassName)) {
                VaultIntegrationsChunkFixCheck.requireConflictingFixInactive(MasuCraftFixesMixinPlugin.class.getClassLoader());
            }
        }
        return true;
    }

    private static boolean isModLoaded(String modId) {
        LoadingModList loadingModList = LoadingModList.get();
        return loadingModList != null && loadingModList.getModFileById(modId) != null;
    }

    private static boolean buildingGadgetsTargetsPresent() {
        LoadingModList loadingModList = LoadingModList.get();
        ModFileInfo buildingGadgetsFile = loadingModList == null ? null : loadingModList.getModFileById("buildinggadgets");
        if (buildingGadgetsFile == null) {
            return false;
        }
        for (String classFile : BUILDING_GADGETS_REQUIRED_CLASS_FILES) {
            if (!Files.exists(buildingGadgetsFile.getFile().findResource(classFile))) {
                LOGGER.warn("Building Gadgets is missing expected class {}; skipping {}", classFile, BUILDING_GADGETS_MIXIN_PACKAGE);
                return false;
            }
        }
        return true;
    }

    /**
     * Only VH Remastered 7285+ ships {@code DripSpark}; older VH builds (and Wolds 7227) skip this mixin so they
     * continue booting without a missing target error.
     */
    private static boolean vaultCarriesClass(String classFilePath) {
        LoadingModList loadingModList = LoadingModList.get();
        ModFileInfo vaultFile = loadingModList == null ? null : loadingModList.getModFileById("the_vault");
        return vaultFile != null && Files.exists(vaultFile.getFile().findResource(classFilePath));
    }

    /**
     * VH Remastered 7307+ (4.0.4) redirects {@code ServerGamePacketListenerImpl.disconnect}'s {@code executeBlocking}
     * call in its own {@code MixinServerPlayNetHandler}; two {@code @Redirect}s of the same call crash the boot.
     */
    private static boolean vaultHandlesOffThreadDisconnect() {
        LoadingModList loadingModList = LoadingModList.get();
        ModFileInfo vaultFile = loadingModList == null ? null : loadingModList.getModFileById("the_vault");
        if (vaultFile == null) {
            return false;
        }
        Path mixinClassFile = vaultFile.getFile().findResource(VAULT_SERVER_PLAY_NET_HANDLER_MIXIN);
        if (!Files.exists(mixinClassFile)) {
            return false;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(Files.readAllBytes(mixinClassFile))
                    .accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            boolean handledByVault = node.methods.stream()
                    .anyMatch(method -> VAULT_DISCONNECT_REDIRECT_METHOD.equals(method.name));
            if (handledByVault) {
                LOGGER.info("The Vault carries its own off-thread disconnect hand-off; ServerGamePacketListenerImplMixin is not applied");
            }
            return handledByVault;
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot inspect " + VAULT_SERVER_PLAY_NET_HANDLER_MIXIN + " in the_vault", failure);
        }
    }

    /**
     * The MasuCrates line on Wolds (1.2.x) ships the same Pickarang filter and {@code @Redirect}s the same
     * {@code getEntitiesOfClass} call in {@code Pickarang.tick}; two redirects of one call fail the boot, so ours steps
     * aside there. The Skyvault line (1.4.x) has no Pickarang mixin and keeps ours.
     */
    private static boolean masuCratesCarriesOwnPickarangMixin() {
        LoadingModList loadingModList = LoadingModList.get();
        ModFileInfo masuCratesFile = loadingModList == null ? null : loadingModList.getModFileById("masucrates");
        if (masuCratesFile == null) {
            return false;
        }
        boolean carriesOwnMixin = Files.exists(masuCratesFile.getFile().findResource(MASUCRATES_PICKARANG_MIXIN_CLASS_FILE));
        if (carriesOwnMixin) {
            LOGGER.info("MasuCrates carries its own Pickarang filter; PickarangMixin is not applied");
        }
        return carriesOwnMixin;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
