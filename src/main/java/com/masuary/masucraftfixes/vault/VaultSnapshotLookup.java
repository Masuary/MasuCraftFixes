package com.masuary.masucraftfixes.vault;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import iskallia.vault.core.vault.Vault;
import iskallia.vault.core.vault.stat.StatsCollector;
import iskallia.vault.core.vault.stat.VaultSnapshot;
import iskallia.vault.init.ModNetwork;
import iskallia.vault.network.message.OpenVaultSnapshotMessage;
import iskallia.vault.world.data.PlayerVaultHistoryData;
import iskallia.vault.world.data.VaultSnapshots;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.GameProfileCache;
import net.minecraftforge.network.NetworkDirection;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToLongFunction;
import java.util.stream.Stream;

public final class VaultSnapshotLookup {

    static final int COLLECT_ALL_WARN_THRESHOLD = 100;

    private static final Logger LOGGER = LogManager.getLogger();
    private static final String VAULT_SNAPSHOTS_CLASS_NAME = "iskallia.vault.world.data.VaultSnapshots";
    private static final AtomicLong INDEXED_OPENS = new AtomicLong();
    private static final AtomicLong INDEXED_LISTS = new AtomicLong();
    private static final AtomicLong COLLECT_ALL_CALLS = new AtomicLong();
    private static final Set<String> WARNED_COLLECT_ALL_CALLERS = ConcurrentHashMap.newKeySet();

    private VaultSnapshotLookup() {
    }

    public static int handleOpen(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        long timestamp = LongArgumentType.getLong(context, "timestamp");
        String targetName = StringArgumentType.getString(context, "player");
        MinecraftServer server = context.getSource().getServer();
        UUID targetUuid = resolveTargetUuid(server, targetName);
        if (targetUuid == null) {
            player.sendMessage(new TextComponent("Unable to find player's IGN: " + targetName).withStyle(ChatFormatting.RED), Util.NIL_UUID);
            return 0;
        }
        VaultSnapshotIndex index = (VaultSnapshotIndex) VaultSnapshots.get(server);
        List<UUID> timestampMatches = timestamp == 0L ? List.of() : index.masucraftfixes$findVaultIdsByTimestamp(timestamp);
        VaultSnapshot found = resolveSnapshotForOpen(
                timestamp,
                timestampMatches,
                () -> index.masucraftfixes$findZeroTimestampVaultIds(PlayerVaultHistoryData.get(server).getVaultIds(targetUuid)),
                VaultSnapshots::get,
                snapshot -> hasFinishedStatsFor(snapshot, targetUuid),
                VaultSnapshot::getTimestamp
        );
        INDEXED_OPENS.incrementAndGet();
        if (found != null) {
            ModNetwork.CHANNEL.sendTo(
                    new OpenVaultSnapshotMessage.S2C(found, targetUuid),
                    player.connection.connection,
                    NetworkDirection.PLAY_TO_CLIENT
            );
        }
        return 0;
    }

    public static int handleList(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        String targetName = StringArgumentType.getString(context, "player");
        MinecraftServer server = context.getSource().getServer();
        UUID targetUuid = resolveTargetUuid(server, targetName);
        if (targetUuid == null) {
            player.sendMessage(new TextComponent("Unable to find player's IGN: " + targetName).withStyle(ChatFormatting.RED), Util.NIL_UUID);
            return 0;
        }
        PlayerVaultHistoryData historyData = PlayerVaultHistoryData.get(server);
        VaultSnapshotIndex index = (VaultSnapshotIndex) VaultSnapshots.get(server);
        List<Long> timestamps = index.masucraftfixes$findSortedTimestamps(historyData.getVaultIds(targetUuid));
        INDEXED_LISTS.incrementAndGet();
        if (timestamps.isEmpty()) {
            if (historyData.isCounting()) {
                historyData.sendStillCountingNotice(player);
            } else {
                player.sendMessage(new TextComponent("No snapshots for " + targetName).withStyle(ChatFormatting.RED), Util.NIL_UUID);
            }
            return 0;
        }
        if (historyData.isCounting()) {
            historyData.sendStillCountingNotice(player);
        }
        SimpleDateFormat dateFormat = new SimpleDateFormat();
        for (long timestamp : timestamps) {
            String command = openCommandFor(timestamp, targetName);
            MutableComponent line = new TextComponent(formatListEntryText(dateFormat, timestamp))
                    .withStyle(style -> style
                            .withColor(ChatFormatting.GREEN)
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new TextComponent("Click to open")))
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command)));
            player.sendMessage(line, Util.NIL_UUID);
        }
        return 0;
    }

    public static <T> T resolveSnapshotForOpen(
            long timestamp,
            List<UUID> timestampMatches,
            Supplier<List<UUID>> zeroTimestampPlayerVaultIds,
            Function<UUID, T> snapshotLoader,
            Predicate<T> hasFinishedPlayerStats,
            ToLongFunction<T> timestampExtractor) {
        if (timestamp != 0L) {
            for (UUID vaultId : timestampMatches) {
                T candidate = snapshotLoader.apply(vaultId);
                if (candidate != null
                        && timestampExtractor.applyAsLong(candidate) == timestamp
                        && hasFinishedPlayerStats.test(candidate)) {
                    return candidate;
                }
            }
        }
        for (UUID vaultId : zeroTimestampPlayerVaultIds.get()) {
            T candidate = snapshotLoader.apply(vaultId);
            if (candidate != null
                    && timestampExtractor.applyAsLong(candidate) == timestamp
                    && hasFinishedPlayerStats.test(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    public static String openCommandFor(long timestamp, String targetName) {
        return "/the_vault open_snapshot open " + timestamp + " " + targetName;
    }

    public static String formatListEntryText(SimpleDateFormat format, long timestamp) {
        return format.format(new Date(timestamp * 1000L)) + " (" + timestamp + ")";
    }

    public static void recordCollectAll(int referenceCount) {
        long calls = COLLECT_ALL_CALLS.incrementAndGet();
        if (referenceCount >= COLLECT_ALL_WARN_THRESHOLD) {
            String caller = StackWalker.getInstance().walk(VaultSnapshotLookup::describeExternalCaller);
            if (WARNED_COLLECT_ALL_CALLERS.add(caller)) {
                LOGGER.warn("VaultSnapshots.collectAll() invoked across {} snapshot references by {} on thread {} (call #{}; subsequent warnings from this caller are suppressed)",
                        referenceCount, caller, Thread.currentThread().getName(), calls);
            }
        }
    }

    public static String describeExternalCaller(Stream<StackWalker.StackFrame> frames) {
        return frames
                .filter(frame -> !isInternalSnapshotFrame(frame.getClassName()))
                .findFirst()
                .map(frame -> frame.getClassName() + "#" + frame.getMethodName() + ":" + frame.getLineNumber())
                .orElse("unknown");
    }

    public static String statusSummary() {
        return "Vault snapshot indexed lookups since start: open=" + INDEXED_OPENS.get()
                + ", list=" + INDEXED_LISTS.get()
                + ", full collectAll scans=" + COLLECT_ALL_CALLS.get();
    }

    private static boolean isInternalSnapshotFrame(String className) {
        return VAULT_SNAPSHOTS_CLASS_NAME.equals(className)
                || VaultSnapshotLookup.class.getName().equals(className);
    }

    private static UUID resolveTargetUuid(MinecraftServer server, String targetName) {
        ServerPlayer onlinePlayer = server.getPlayerList().getPlayerByName(targetName);
        if (onlinePlayer != null) {
            return onlinePlayer.getUUID();
        }
        GameProfileCache profileCache = server.getProfileCache();
        if (profileCache == null) {
            return null;
        }
        return profileCache.get(targetName).map(GameProfile::getId).orElse(null);
    }

    private static boolean hasFinishedStatsFor(VaultSnapshot snapshot, UUID targetUuid) {
        if (snapshot == null || snapshot.getEnd() == null) {
            return false;
        }
        StatsCollector stats = snapshot.getEnd().get(Vault.STATS);
        return stats != null && stats.getMap().containsKey(targetUuid);
    }
}
