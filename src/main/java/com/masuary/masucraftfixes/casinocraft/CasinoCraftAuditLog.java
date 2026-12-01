package com.masuary.masucraftfixes.casinocraft;

import com.masuary.masucraftfixes.MasuCraftFixes;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Appends one line per audit event to {@code logs/casinocraft-audit.log}: ISO timestamp, {@code event=NAME}, then
 * space-separated {@code key=value} details (text values through {@link #quoted}).
 */
final class CasinoCraftAuditLog {

    private static final Path AUDIT_LOG = Path.of("logs", "casinocraft-audit.log");

    private CasinoCraftAuditLog() {
    }

    static synchronized void write(String event, String details) {
        String line = DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(ZonedDateTime.now())
                + " event=" + event + " " + details + System.lineSeparator();
        try {
            Files.createDirectories(AUDIT_LOG.getParent());
            Files.writeString(AUDIT_LOG, line, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException failure) {
            MasuCraftFixes.LOGGER.warn("[CasinoCraftAudit] Could not write {}", AUDIT_LOG, failure);
        }
    }

    static String quoted(String value) {
        if (value == null) {
            return "\"null\"";
        }
        return "\"" + value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", "\\r")
                .replace("\n", "\\n") + "\"";
    }
}
