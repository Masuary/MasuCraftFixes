package com.masuary.masucraftfixes.casinocraft;

import com.masuary.masucraftfixes.MasuCraftFixes;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static com.masuary.masucraftfixes.casinocraft.CasinoCraftAuditLog.quoted;
import static com.masuary.masucraftfixes.casinocraft.CasinoCraftFields.instanceField;
import static com.masuary.masucraftfixes.casinocraft.CasinoCraftFields.intField;
import static com.masuary.masucraftfixes.casinocraft.CasinoCraftFields.staticBooleanField;
import static com.masuary.masucraftfixes.casinocraft.CasinoCraftFields.staticField;
import static com.masuary.masucraftfixes.casinocraft.CasinoCraftFields.staticIntField;

/**
 * Audit trail of CasinoCraft card-table money moves (blackjack withdrawals, 2026-06-01 on Wolds): who opened a table's
 * admin menu, which packets asked for tokens or rewards, and every tick in which a table's stored tokens or rewards went
 * down, attributed to the last player who acted on that table within 30 s.
 *
 * <p>CasinoCraft handles its packets on the netty thread and keeps their contents in static fields, then queues the
 * real change for the server thread. The packet hooks therefore copy those static fields at once and queue the audit
 * with {@code enqueueWork}: it runs on the server thread just before CasinoCraft's own queued work, so it reads the
 * table as it was before the change and never touches the world off-thread.
 */
public final class CasinoCraftAudit {

    private static final long ACTOR_TTL_MILLIS = 30_000L;
    private static final String NETWORK_PACKAGE = "mod.casinocraft.network.";
    private static final String SETTING_MESSAGE = NETWORK_PACKAGE + "MessageSettingServer";
    private static final String INVENTORY_MESSAGE = NETWORK_PACKAGE + "MessageInventoryServer";
    private static final String PLAYER_MESSAGE = NETWORK_PACKAGE + "MessagePlayerServer";
    private static final String START_MESSAGE = NETWORK_PACKAGE + "MessageStartServer";
    private static final String STATE_MESSAGE = NETWORK_PACKAGE + "MessageStateServer";
    private static final String SCORE_MESSAGE = NETWORK_PACKAGE + "MessageScoreServer";
    private static final int KEY_SLOT = 0;
    private static final int INPUT_OUTPUT_SLOT = 2;
    private static final int SETTING_TOKEN_OUT_INDEX = 12;
    private static final int SETTING_REWARD_OUT_INDEX = 14;

    private static final Map<String, Actor> LAST_ACTORS = new ConcurrentHashMap<>();
    private static final Map<String, TableSnapshot> TICK_SNAPSHOTS = new ConcurrentHashMap<>();

    private CasinoCraftAudit() {
    }

    public static void onAdminMenuOpened(Player player, AbstractContainerMenu menu, Object menuProvider) {
        if (player == null || player.level.isClientSide || menu == null || !isAdminMenu(menu.getClass().getName())) {
            return;
        }
        Object table = instanceField(menuProvider, "board");
        if (!(table instanceof BlockEntity tableBlockEntity)) {
            return;
        }
        BlockPos position = tableBlockEntity.getBlockPos();
        Actor actor = rememberActor(player, position, "admin_menu_open");
        CasinoCraftAuditLog.write("admin_access", actor.describe()
                + " menu=" + menu.getClass().getSimpleName()
                + " table=" + quoted(formatTable(player.level, position))
                + " storageToken=" + intField(table, "storageToken", -1)
                + " storageReward=" + intField(table, "storageReward", -1)
                + " ioSlot=" + quoted(stackName(slot(table, INPUT_OUTPUT_SLOT)))
                + " keySlot=" + quoted(stackName(slot(table, KEY_SLOT))));
    }

    public static void onSettingPacket(Supplier<NetworkEvent.Context> contextSupplier) {
        int[] packetData = staticField(SETTING_MESSAGE, "packetData") instanceof int[] data ? data.clone() : null;
        BlockPos position = (BlockPos) staticField(SETTING_MESSAGE, "pos");
        if (packetData == null || packetData.length <= SETTING_REWARD_OUT_INDEX || position == null) {
            return;
        }
        boolean tokenOut = packetData[SETTING_TOKEN_OUT_INDEX] == 1;
        boolean rewardOut = packetData[SETTING_REWARD_OUT_INDEX] == 1;
        if (!tokenOut && !rewardOut) {
            return;
        }
        auditOnServerThread(contextSupplier, "transfer_out_request", player -> {
            Object table = player.level.getBlockEntity(position);
            String action = tokenOut && rewardOut ? "transfer_token_reward_out_request"
                    : tokenOut ? "transfer_token_out_request" : "transfer_reward_out_request";
            Actor actor = rememberActor(player, position, action);
            CasinoCraftAuditLog.write("transfer_out_request", actor.describe()
                    + " tokenOut=" + tokenOut
                    + " rewardOut=" + rewardOut
                    + " table=" + quoted(formatTable(player.level, position))
                    + tableStorage(table)
                    + " ioSlot=" + quoted(stackName(slot(table, INPUT_OUTPUT_SLOT))));
        });
    }

    public static void onInventoryPacket(Supplier<NetworkEvent.Context> contextSupplier) {
        BlockPos position = (BlockPos) staticField(INVENTORY_MESSAGE, "pos");
        if (position == null) {
            return;
        }
        int newStorageToken = staticIntField(INVENTORY_MESSAGE, "storageToken", -1);
        int newStorageReward = staticIntField(INVENTORY_MESSAGE, "storagePrize", -1);
        auditOnServerThread(contextSupplier, "inventory_storage_decrease", player -> {
            Object table = player.level.getBlockEntity(position);
            int oldStorageToken = intField(table, "storageToken", -1);
            int oldStorageReward = intField(table, "storageReward", -1);
            if (newStorageToken >= oldStorageToken && newStorageReward >= oldStorageReward) {
                return;
            }
            Actor actor = rememberActor(player, position, "inventory_storage_decrease_packet");
            CasinoCraftAuditLog.write("inventory_storage_decrease", actor.describe()
                    + " table=" + quoted(formatTable(player.level, position))
                    + " storageToken=" + oldStorageToken + "->" + newStorageToken
                    + " storageReward=" + oldStorageReward + "->" + newStorageReward
                    + " ioSlotBefore=" + quoted(stackName(slot(table, INPUT_OUTPUT_SLOT))));
        });
    }

    public static void onPlayerPacket(Supplier<NetworkEvent.Context> contextSupplier) {
        ItemStack stack = staticField(PLAYER_MESSAGE, "stack") instanceof ItemStack packetStack ? packetStack.copy() : ItemStack.EMPTY;
        int amount = staticIntField(PLAYER_MESSAGE, "amount", 0);
        String event = amount < 0 ? "player_token_removed" : "player_token_added";
        auditOnServerThread(contextSupplier, event, player -> {
            BlockPos position = openCasinoMenuPosition(player);
            Object table = position == null ? null : player.level.getBlockEntity(position);
            Actor actor = position == null ? Actor.of(player, event) : rememberActor(player, position, event);
            CasinoCraftAuditLog.write(event, actor.describe()
                    + " amount=" + amount
                    + " item=" + quoted(stackName(stack))
                    + " menu=" + quoted(player.containerMenu == null ? "none" : player.containerMenu.getClass().getName())
                    + " table=" + quoted(formatNullableTable(player.level, position))
                    + tableStorage(table));
        });
    }

    public static void onStartPacket(Supplier<NetworkEvent.Context> contextSupplier) {
        String packetName = String.valueOf(staticField(START_MESSAGE, "name"));
        int seed = staticIntField(START_MESSAGE, "seed", -2);
        BlockPos position = (BlockPos) staticField(START_MESSAGE, "pos");
        String event = seed > -1 ? "game_start" : "game_join";
        auditOnServerThread(contextSupplier, event, player -> {
            Object table = position == null ? null : player.level.getBlockEntity(position);
            Actor actor = position == null ? Actor.of(player, event) : rememberActor(player, position, event);
            CasinoCraftAuditLog.write(event, actor.describe()
                    + " packetName=" + quoted(packetName)
                    + " seed=" + seed
                    + " table=" + quoted(formatNullableTable(player.level, position))
                    + tableStorage(table)
                    + tableGame(table));
        });
    }

    public static void onStatePacket(Supplier<NetworkEvent.Context> contextSupplier) {
        boolean system = staticBooleanField(STATE_MESSAGE, "system", false);
        int state = staticIntField(STATE_MESSAGE, "state", Integer.MIN_VALUE);
        BlockPos position = (BlockPos) staticField(STATE_MESSAGE, "pos");
        String event = system ? "system_state" : "game_action";
        auditOnServerThread(contextSupplier, event, player -> {
            Object table = position == null ? null : player.level.getBlockEntity(position);
            Actor actor = position == null ? Actor.of(player, event) : rememberActor(player, position, event);
            CasinoCraftAuditLog.write(event, actor.describe()
                    + " system=" + system
                    + " state=" + state
                    + " action=" + quoted(actionName(system, state))
                    + " table=" + quoted(formatNullableTable(player.level, position))
                    + tableStorage(table)
                    + tableGame(table));
        });
    }

    public static void onScorePacket(Supplier<NetworkEvent.Context> contextSupplier) {
        String names = String.valueOf(staticField(SCORE_MESSAGE, "names"));
        int points = staticIntField(SCORE_MESSAGE, "points", 0);
        BlockPos position = (BlockPos) staticField(SCORE_MESSAGE, "pos");
        auditOnServerThread(contextSupplier, "score_submit", player -> {
            Object table = position == null ? null : player.level.getBlockEntity(position);
            Actor actor = position == null ? Actor.of(player, "score_submit") : rememberActor(player, position, "score_submit");
            CasinoCraftAuditLog.write("score_submit", actor.describe()
                    + " packetName=" + quoted(names)
                    + " points=" + points
                    + " table=" + quoted(formatNullableTable(player.level, position))
                    + tableStorage(table)
                    + tableGame(table));
        });
    }

    public static void beforeTableTick(Level level, BlockPos position, Object table) {
        if (level == null || level.isClientSide || position == null) {
            return;
        }
        TICK_SNAPSHOTS.put(tableKey(level, position), new TableSnapshot(intField(table, "storageToken", -1),
                intField(table, "storageReward", -1), slot(table, INPUT_OUTPUT_SLOT).copy()));
    }

    public static void afterTableTick(Level level, BlockPos position, Object table) {
        if (level == null || level.isClientSide || position == null) {
            return;
        }
        String key = tableKey(level, position);
        TableSnapshot before = TICK_SNAPSHOTS.remove(key);
        if (before == null) {
            return;
        }
        int afterStorageToken = intField(table, "storageToken", -1);
        int afterStorageReward = intField(table, "storageReward", -1);
        int tokenDelta = before.storageToken() - afterStorageToken;
        int rewardDelta = before.storageReward() - afterStorageReward;
        if (tokenDelta <= 0 && rewardDelta <= 0) {
            return;
        }
        Actor actor = recentActor(key);
        CasinoCraftAuditLog.write("withdrawal_executed", "actor=" + quoted(actor.name())
                + " uuid=" + actor.uuid()
                + " action=" + actor.action()
                + " table=" + quoted(formatTable(level, position))
                + " tokenDelta=" + Math.max(tokenDelta, 0)
                + " rewardDelta=" + Math.max(rewardDelta, 0)
                + " storageToken=" + before.storageToken() + "->" + afterStorageToken
                + " storageReward=" + before.storageReward() + "->" + afterStorageReward
                + " ioSlot=" + quoted(stackName(before.inputOutputSlot())) + "->"
                + quoted(stackName(slot(table, INPUT_OUTPUT_SLOT))));
    }

    static String actionName(boolean system, int state) {
        if (!system) {
            return switch (state) {
                case 0 -> "hit";
                case 1 -> "stand";
                case 2 -> "split";
                case 3 -> "double";
                default -> "game_action_" + state;
            };
        }
        return switch (state) {
            case -1 -> "toggle_pause";
            case -2 -> "reset_game";
            case -3 -> "reset_players";
            default -> state >= 10 ? "clear_reward_" + (state - 10) : "set_turnstate_" + state;
        };
    }

    static boolean isAdminMenu(String menuClassName) {
        return menuClassName.equals("mod.casinocraft.menu.block.MenuCardTable")
                || menuClassName.equals("mod.casinocraft.menu.block.MenuArcade")
                || menuClassName.equals("mod.casinocraft.menu.block.MenuSlotMachine");
    }

    private static void auditOnServerThread(Supplier<NetworkEvent.Context> contextSupplier, String event,
                                            Consumer<ServerPlayer> audit) {
        NetworkEvent.Context context = contextSupplier == null ? null : contextSupplier.get();
        ServerPlayer player = context == null ? null : context.getSender();
        if (player == null) {
            return;
        }
        context.enqueueWork(() -> {
            try {
                audit.accept(player);
            } catch (RuntimeException failure) {
                MasuCraftFixes.LOGGER.warn("[CasinoCraftAudit] Could not audit {} for {}", event,
                        player.getGameProfile().getName(), failure);
            }
        });
    }

    private static Actor rememberActor(Player player, BlockPos position, String action) {
        Actor actor = Actor.of(player, action);
        LAST_ACTORS.put(tableKey(player.level, position), actor);
        return actor;
    }

    private static Actor recentActor(String key) {
        Actor actor = LAST_ACTORS.get(key);
        if (actor == null || System.currentTimeMillis() - actor.timeMillis() > ACTOR_TTL_MILLIS) {
            return new Actor("unknown", null, "none_recent", 0L);
        }
        return actor;
    }

    private static BlockPos openCasinoMenuPosition(ServerPlayer player) {
        AbstractContainerMenu menu = player.containerMenu;
        if (menu == null || !menu.getClass().getName().startsWith("mod.casinocraft.menu.")) {
            return null;
        }
        return CasinoCraftFields.invokeWithoutArguments(menu, "pos") instanceof BlockPos position ? position : null;
    }

    private static String tableStorage(Object table) {
        return " storageToken=" + intField(table, "storageToken", -1)
                + " storageReward=" + intField(table, "storageReward", -1);
    }

    private static String tableGame(Object table) {
        Object logic = instanceField(table, "logic");
        String currentPlayers = instanceField(logic, "currentPlayer") instanceof String[] players
                ? String.join(",", players) : "unknown";
        String rewards = instanceField(logic, "reward") instanceof int[] rewardValues
                ? joinInts(rewardValues) : "unknown";
        return " turnstate=" + intField(logic, "turnstate", -1)
                + " currentPlayers=" + quoted(currentPlayers)
                + " rewards=" + quoted(rewards);
    }

    private static String joinInts(int[] values) {
        StringBuilder joined = new StringBuilder();
        for (int index = 0; index < values.length; index++) {
            if (index > 0) {
                joined.append(',');
            }
            joined.append(values[index]);
        }
        return joined.toString();
    }

    private static String tableKey(Level level, BlockPos position) {
        return level.dimension().location() + ":" + position.getX() + "," + position.getY() + "," + position.getZ();
    }

    private static String formatTable(Level level, BlockPos position) {
        return level.dimension().location() + " " + position.getX() + " " + position.getY() + " " + position.getZ();
    }

    private static String formatNullableTable(Level level, BlockPos position) {
        return position == null ? "unknown" : formatTable(level, position);
    }

    private static ItemStack slot(Object table, int slotIndex) {
        if (table instanceof Container container && slotIndex >= 0 && slotIndex < container.getContainerSize()) {
            return container.getItem(slotIndex);
        }
        return ItemStack.EMPTY;
    }

    private static String stackName(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return "empty";
        }
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return stack.getCount() + "x " + itemId + " \"" + stack.getHoverName().getString() + "\"";
    }

    private record Actor(String name, UUID uuid, String action, long timeMillis) {

        static Actor of(Player player, String action) {
            return new Actor(player.getGameProfile().getName(), player.getUUID(), action, System.currentTimeMillis());
        }

        String describe() {
            return "player=" + quoted(name) + " uuid=" + uuid;
        }
    }

    private record TableSnapshot(int storageToken, int storageReward, ItemStack inputOutputSlot) {
    }
}
