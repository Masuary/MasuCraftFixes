package com.masuary.masucraftfixes.buildinggadgets;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.saveddata.SavedData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BuildingGadgetsBackupReaderTest {

    @TempDir
    Path tempDir;

    @Test
    void loadsOldBackupMarksDirtyAndQuarantinesCorruptMain() throws IOException {
        Path mainPath = tempDir.resolve("buildinggadgets_template_save.dat");
        Path oldPath = BuildingGadgetsBackupReader.withSuffix(mainPath, BuildingGadgetsBackupReader.BACKUP_SUFFIX);
        Files.writeString(mainPath, "corrupt-main", StandardCharsets.UTF_8);
        writeValidSave(oldPath.toFile(), "from-old");

        DummySavedData loaded = BuildingGadgetsBackupReader.readWithBackupFallback(mainPath.toFile(), DummySavedData::new);

        assertNotNull(loaded);
        assertEquals("from-old", loaded.value);
        assertTrue(loaded.isDirty());
        assertTrue(Files.notExists(mainPath));
        assertTrue(Files.isRegularFile(oldPath));
        assertEquals(1, countMatching(tempDir, "buildinggadgets_template_save.dat.broken-"));
    }

    @Test
    void recoversFromNewFileWhenMainAndOldAreMissing() throws IOException {
        Path mainPath = tempDir.resolve("buildinggadgets_template_save.dat");
        Path newPath = BuildingGadgetsBackupReader.withSuffix(mainPath, BuildingGadgetsBackupReader.WRITING_SUFFIX);
        writeValidSave(newPath.toFile(), "from-new");

        DummySavedData loaded = BuildingGadgetsBackupReader.readWithBackupFallback(mainPath.toFile(), DummySavedData::new);

        assertNotNull(loaded);
        assertEquals("from-new", loaded.value);
        assertTrue(loaded.isDirty());
    }

    @Test
    void movesBothCorruptFilesAsideWithoutSameSecondCollision() throws IOException {
        Path mainPath = tempDir.resolve("buildinggadgets_template_save.dat");
        Path oldPath = BuildingGadgetsBackupReader.withSuffix(mainPath, BuildingGadgetsBackupReader.BACKUP_SUFFIX);

        Files.writeString(mainPath, "corrupt-1", StandardCharsets.UTF_8);
        Files.writeString(oldPath, "corrupt-old-1", StandardCharsets.UTF_8);
        assertNull(BuildingGadgetsBackupReader.readWithBackupFallback(mainPath.toFile(), DummySavedData::new));

        Files.writeString(mainPath, "corrupt-2", StandardCharsets.UTF_8);
        Files.writeString(oldPath, "corrupt-old-2", StandardCharsets.UTF_8);
        assertNull(BuildingGadgetsBackupReader.readWithBackupFallback(mainPath.toFile(), DummySavedData::new));

        assertEquals(2, countMatching(tempDir, "buildinggadgets_template_save.dat.broken-"));
        assertEquals(2, countMatching(tempDir, "buildinggadgets_template_save.dat_old.broken-"));
    }

    private static void writeValidSave(File file, String marker) throws IOException {
        CompoundTag data = new CompoundTag();
        data.putString("marker", marker);
        CompoundTag root = new CompoundTag();
        root.put("data", data);
        NbtIo.writeCompressed(root, file);
    }

    private static long countMatching(Path dir, String prefix) throws IOException {
        try (var stream = Files.list(dir)) {
            List<Path> matches = stream.filter(p -> p.getFileName().toString().startsWith(prefix)).toList();
            return matches.size();
        }
    }

    private static final class DummySavedData extends SavedData {
        final String value;

        DummySavedData(CompoundTag tag) {
            this.value = tag.getString("marker");
        }

        @Override
        public CompoundTag save(CompoundTag compoundTag) {
            compoundTag.putString("marker", value);
            return compoundTag;
        }
    }
}
