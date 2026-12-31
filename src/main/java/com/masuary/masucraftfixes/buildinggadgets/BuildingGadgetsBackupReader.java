package com.masuary.masucraftfixes.buildinggadgets;

import com.masuary.masucraftfixes.MasuCraftFixes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.PushbackInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

public final class BuildingGadgetsBackupReader {

    public static final String TEMPLATE_SAVE_NAME = "buildinggadgets_template_save";
    public static final String BACKUP_SUFFIX = "_old";
    public static final String WRITING_SUFFIX = "_new";
    private static final String DATA_KEY = "data";
    private static final String BROKEN_SUFFIX = ".broken-";
    private static final DateTimeFormatter BROKEN_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final int GZIP_FIRST_BYTE = 0x1F;
    private static final int GZIP_SECOND_BYTE = 0x8B;

    private BuildingGadgetsBackupReader() {
    }

    @Nullable
    public static <T extends SavedData> T readWithBackupFallback(File mainFile, Function<CompoundTag, T> reader) {
        List<File> candidates = List.of(
                mainFile,
                withSuffix(mainFile, BACKUP_SUFFIX),
                withSuffix(mainFile, WRITING_SUFFIX));
        List<File> unreadable = new ArrayList<>();
        for (File candidate : candidates) {
            if (!candidate.isFile()) {
                continue;
            }
            T loaded = tryRead(candidate, reader);
            if (loaded != null) {
                if (!candidate.equals(mainFile)) {
                    loaded.setDirty();
                    // Move unreadable main/prior files aside immediately so the first save's safeReplaceFile
                    // does not delete the only good _old backup and rotate a corrupt file into _old.
                    if (!unreadable.isEmpty()) {
                        moveUnreadableAside(mainFile, unreadable, true);
                    }
                    MasuCraftFixes.LOGGER.warn("{} could not be read, loaded {} instead and marked dirty",
                            mainFile.getName(), candidate.getName());
                }
                return loaded;
            }
            unreadable.add(candidate);
        }
        if (!unreadable.isEmpty()) {
            moveUnreadableAside(mainFile, unreadable, false);
        }
        return null;
    }

    public static Path withSuffix(Path file, String suffix) {
        Path fileName = file.getFileName();
        if (fileName == null) {
            throw new IllegalArgumentException("Path has no file name: " + file);
        }
        return file.resolveSibling(fileName + suffix);
    }

    public static File withSuffix(File file, String suffix) {
        return new File(file.getParentFile(), file.getName() + suffix);
    }

    @Nullable
    private static <T extends SavedData> T tryRead(File candidate, Function<CompoundTag, T> reader) {
        try {
            CompoundTag root = readTag(candidate);
            return reader.apply(root.getCompound(DATA_KEY));
        } catch (IOException | RuntimeException failure) {
            MasuCraftFixes.LOGGER.error("Could not read {}", candidate.getName(), failure);
            return null;
        }
    }

    public static CompoundTag readTag(File file) throws IOException {
        try (PushbackInputStream input = new PushbackInputStream(new FileInputStream(file), 2)) {
            if (startsWithGzipHeader(input)) {
                return NbtIo.readCompressed(input);
            }
            try (DataInputStream dataInput = new DataInputStream(input)) {
                return NbtIo.read(dataInput);
            }
        }
    }

    private static boolean startsWithGzipHeader(PushbackInputStream input) throws IOException {
        byte[] header = new byte[2];
        int bytesRead = input.read(header, 0, 2);
        if (bytesRead > 0) {
            input.unread(header, 0, bytesRead);
        }
        return bytesRead == 2
                && (header[0] & 0xFF) == GZIP_FIRST_BYTE
                && (header[1] & 0xFF) == GZIP_SECOND_BYTE;
    }

    private static void moveUnreadableAside(File mainFile, List<File> unreadableFiles, boolean recoveredFromFallback) {
        String stamp = BROKEN_STAMP.format(LocalDateTime.now());
        for (File unreadable : unreadableFiles) {
            Path destination = uniqueBrokenPath(unreadable.toPath(), stamp);
            try {
                Files.move(unreadable.toPath(), destination);
            } catch (IOException moveFailure) {
                throw new IllegalStateException(
                        unreadable + " could not be read and could not be moved aside to " + destination, moveFailure);
            }
        }
        if (recoveredFromFallback) {
            MasuCraftFixes.LOGGER.warn(
                    "Moved unreadable {} file(s) aside with {}{} before resuming from backup",
                    mainFile.getName(), BROKEN_SUFFIX, stamp);
        } else {
            MasuCraftFixes.LOGGER.error(
                    "Could not read {} or its backups; moved unreadable files aside with {}{} and started fresh",
                    mainFile.getName(), BROKEN_SUFFIX, stamp);
        }
    }

    private static Path uniqueBrokenPath(Path source, String stamp) {
        Path base = withSuffix(source, BROKEN_SUFFIX + stamp);
        if (!Files.exists(base)) {
            return base;
        }
        for (int index = 1; ; index++) {
            Path numbered = withSuffix(source, BROKEN_SUFFIX + stamp + "-" + index);
            if (!Files.exists(numbered)) {
                return numbered;
            }
        }
    }
}
