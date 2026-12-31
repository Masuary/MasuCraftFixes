package com.masuary.masucraftfixes;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MasuCraftFixesMixinPluginTest {

    @Test
    void vaultIntegrationsCheckIsWiredToTheRegisteredNetworkListenerMixin() throws IOException {
        JsonObject mixinConfig = readMixinConfig();
        String mixinPackage = mixinConfig.get("package").getAsString();
        List<String> registeredMixins = new ArrayList<>();
        for (JsonElement mixin : mixinConfig.getAsJsonArray("mixins")) {
            registeredMixins.add(mixinPackage + "." + mixin.getAsString());
        }

        assertEquals(MasuCraftFixesMixinPlugin.class.getName(), mixinConfig.get("plugin").getAsString());
        assertTrue(registeredMixins.contains(MasuCraftFixesMixinPlugin.NETWORK_LISTENER_MIXIN), registeredMixins.toString());
        assertTrue(MasuCraftFixesMixinPlugin.NETWORK_LISTENER_MIXIN.startsWith(MasuCraftFixesMixinPlugin.REFINED_STORAGE_MIXIN_PACKAGE));
        assertTrue(Files.isRegularFile(Path.of("src/main/java",
                MasuCraftFixesMixinPlugin.NETWORK_LISTENER_MIXIN.replace('.', '/') + ".java")));
    }

    @Test
    void pickarangGateNamesTheRegisteredPickarangMixin() throws IOException {
        List<String> registeredMixins = registeredMixinClassNames(readMixinConfig());

        assertTrue(registeredMixins.contains(MasuCraftFixesMixinPlugin.PICKARANG_MIXIN), registeredMixins.toString());
        assertTrue(Files.isRegularFile(sourceFileOf(MasuCraftFixesMixinPlugin.PICKARANG_MIXIN)));
    }

    @Test
    void dripSparkGateNamesTheRegisteredDripSparkMixin() throws IOException {
        List<String> registeredMixins = registeredMixinClassNames(readMixinConfig());

        assertTrue(registeredMixins.contains(MasuCraftFixesMixinPlugin.DRIP_SPARK_MIXIN), registeredMixins.toString());
        assertTrue(Files.isRegularFile(sourceFileOf(MasuCraftFixesMixinPlugin.DRIP_SPARK_MIXIN)));
    }

    @Test
    void clientboundPacketGuardGatesNameRegisteredMixins() throws IOException {
        List<String> registeredMixins = registeredMixinClassNames(readMixinConfig());

        assertTrue(registeredMixins.contains(MasuCraftFixesMixinPlugin.PLAYER_CHARGE_MESSAGE_MIXIN), registeredMixins.toString());
        assertTrue(Files.isRegularFile(sourceFileOf(MasuCraftFixesMixinPlugin.PLAYER_CHARGE_MESSAGE_MIXIN)));
        assertTrue(registeredMixins.contains(MasuCraftFixesMixinPlugin.SHELL_QUILLS_MESSAGE_MIXIN), registeredMixins.toString());
        assertTrue(Files.isRegularFile(sourceFileOf(MasuCraftFixesMixinPlugin.SHELL_QUILLS_MESSAGE_MIXIN)));
    }

    @Test
    void everyCasinoCraftMixinIsRegisteredAndGatedOnCasinoCraft() throws IOException {
        List<String> registeredCasinoCraftMixins = registeredMixinClassNames(readMixinConfig()).stream()
                .filter(mixin -> mixin.startsWith(MasuCraftFixesMixinPlugin.CASINOCRAFT_MIXIN_PACKAGE))
                .toList();

        assertEquals(8, registeredCasinoCraftMixins.size(), registeredCasinoCraftMixins.toString());
        for (String mixin : registeredCasinoCraftMixins) {
            assertTrue(Files.isRegularFile(sourceFileOf(mixin)), mixin);
        }
        try (var sourceFiles = Files.list(sourceFileOf(MasuCraftFixesMixinPlugin.CASINOCRAFT_MIXIN_PACKAGE + "X").getParent())) {
            assertEquals(registeredCasinoCraftMixins.size(), sourceFiles.count(), "every CasinoCraft mixin source is registered");
        }
    }

    @Test
    void serverVaultsMixinIsRegisteredAndSourceExists() throws IOException {
        List<String> registeredMixins = registeredMixinClassNames(readMixinConfig());
        String serverVaultsMixin = "com.masuary.masucraftfixes.mixin.ServerVaultsMixin";

        assertTrue(registeredMixins.contains(serverVaultsMixin), registeredMixins.toString());
        assertTrue(Files.isRegularFile(sourceFileOf(serverVaultsMixin)));
    }

    @Test
    void blockableEventLoopMixinIsRegisteredAndSourceExists() throws IOException {
        List<String> registeredMixins = registeredMixinClassNames(readMixinConfig());
        String blockableEventLoopMixin = "com.masuary.masucraftfixes.mixin.BlockableEventLoopMixin";

        assertTrue(registeredMixins.contains(blockableEventLoopMixin), registeredMixins.toString());
        assertTrue(Files.isRegularFile(sourceFileOf(blockableEventLoopMixin)));
    }

    @Test
    void naturalSpawnerMixinIsRegisteredAndSourceExists() throws IOException {
        List<String> registeredMixins = registeredMixinClassNames(readMixinConfig());
        String naturalSpawnerMixin = "com.masuary.masucraftfixes.mixin.NaturalSpawnerMixin";

        assertTrue(registeredMixins.contains(naturalSpawnerMixin), registeredMixins.toString());
        assertTrue(Files.isRegularFile(sourceFileOf(naturalSpawnerMixin)));
    }

    @Test
    void statCollectorMixinIsRegisteredAndSourceExists() throws IOException {
        List<String> registeredMixins = registeredMixinClassNames(readMixinConfig());
        String statCollectorMixin = "com.masuary.masucraftfixes.mixin.StatCollectorMixin";

        assertTrue(registeredMixins.contains(statCollectorMixin), registeredMixins.toString());
        assertTrue(Files.isRegularFile(sourceFileOf(statCollectorMixin)));
    }

    @Test
    void vaultSnapshotMixinsAreRegisteredAndSourcesExist() throws IOException {
        List<String> registeredMixins = registeredMixinClassNames(readMixinConfig());

        assertTrue(registeredMixins.contains(MasuCraftFixesMixinPlugin.VAULT_SNAPSHOTS_MIXIN), registeredMixins.toString());
        assertTrue(Files.isRegularFile(sourceFileOf(MasuCraftFixesMixinPlugin.VAULT_SNAPSHOTS_MIXIN)));
        assertTrue(registeredMixins.contains(MasuCraftFixesMixinPlugin.OPEN_VAULT_SNAPSHOT_COMMAND_MIXIN), registeredMixins.toString());
        assertTrue(Files.isRegularFile(sourceFileOf(MasuCraftFixesMixinPlugin.OPEN_VAULT_SNAPSHOT_COMMAND_MIXIN)));
    }

    @Test
    void vaultPlayerHistoricDataMessageMixinIsRegisteredAndSourceExists() throws IOException {
        List<String> registeredMixins = registeredMixinClassNames(readMixinConfig());

        assertTrue(registeredMixins.contains(MasuCraftFixesMixinPlugin.VAULT_PLAYER_HISTORIC_DATA_MESSAGE_MIXIN), registeredMixins.toString());
        assertTrue(Files.isRegularFile(sourceFileOf(MasuCraftFixesMixinPlugin.VAULT_PLAYER_HISTORIC_DATA_MESSAGE_MIXIN)));
    }

    @Test
    void everyBuildingGadgetsMixinIsRegisteredAndGatedOnBuildingGadgets() throws IOException {
        List<String> registeredBuildingGadgetsMixins = registeredMixinClassNames(readMixinConfig()).stream()
                .filter(mixin -> mixin.startsWith(MasuCraftFixesMixinPlugin.BUILDING_GADGETS_MIXIN_PACKAGE))
                .toList();

        assertEquals(9, registeredBuildingGadgetsMixins.size(), registeredBuildingGadgetsMixins.toString());
        for (String mixin : registeredBuildingGadgetsMixins) {
            assertTrue(Files.isRegularFile(sourceFileOf(mixin)), mixin);
        }
        try (var sourceFiles = Files.list(sourceFileOf(MasuCraftFixesMixinPlugin.BUILDING_GADGETS_MIXIN_PACKAGE + "X").getParent())) {
            assertEquals(registeredBuildingGadgetsMixins.size(), sourceFiles.count(), "every Building Gadgets mixin source is registered");
        }
    }

    private static List<String> registeredMixinClassNames(JsonObject mixinConfig) {
        String mixinPackage = mixinConfig.get("package").getAsString();
        List<String> registeredMixins = new ArrayList<>();
        for (JsonElement mixin : mixinConfig.getAsJsonArray("mixins")) {
            registeredMixins.add(mixinPackage + "." + mixin.getAsString());
        }
        return registeredMixins;
    }

    private static Path sourceFileOf(String className) {
        return Path.of("src/main/java", className.replace('.', '/') + ".java");
    }

    private static JsonObject readMixinConfig() throws IOException {
        try (InputStream configStream = MasuCraftFixesMixinPluginTest.class.getResourceAsStream("/mixins.masucraftfixes.json")) {
            assertNotNull(configStream, "mixins.masucraftfixes.json is not on the test classpath");
            return JsonParser.parseReader(new InputStreamReader(configStream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
