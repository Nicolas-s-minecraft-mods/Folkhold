package io.github.nicolasgoyon.folkhold.world.village.structure;

import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.faction.Reputations;
import io.github.nicolasgoyon.folkhold.world.group.SmallShips;
import io.github.nicolasgoyon.folkhold.world.notice.Notices;
import io.github.nicolasgoyon.folkhold.world.settlement.SettlementData;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.VillageHearts;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.level.WorldGenLevel;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The moored ship of a port (see {@link PortPiece}): with the optional mod Small Ships, the smallest ship of the mod
 * (see {@link SmallShips}) floats at the end of the middle jetty, across the jetty. With no Small Ships, the middle
 * jetty has a vanilla boat (see {@link MooredBoats}).
 *
 * <ul>
 *   <li>The port places the ship once, at the generation. The ship needs open water under its full hull: with less
 *       water, the jetty has the vanilla boat.</li>
 *   <li>The ship belongs to the village. A player who gets into it gets a warning. A player takes the ship when it is
 *       more than {@link #TAKE_DISTANCE} blocks from its mooring with the player on board, or when the player breaks
 *       it. The player then loses {@link WorldConfig#REPUTATION_TAKE_SHIP} reputation with the village, once.</li>
 *   <li>A ship that a player took belongs to no village. A ship of a village in ruins is free. The ship has its mooring
 *       in its data while it belongs to the village (see {@link #MOORING_TAG}).</li>
 *   <li>A creative player takes the ship with no loss.</li>
 * </ul>
 */
public final class PortShips {
    /** Key in the persistent data of a ship: the position of its mooring, while the ship belongs to the village. */
    public static final String MOORING_TAG = "folkhold_world:port_ship";
    /** The distance from the end of the jetty to the middle of the ship, in rows. */
    public static final int DISTANCE = 3;
    /** The hull of the ship on each side of its middle, along the ship: the cog is about 8 blocks long. */
    public static final int HALF_LENGTH = 4;
    /** The hull of the ship on each side of its middle, across the ship. */
    public static final int HALF_WIDTH = 1;
    /** A ship farther than this distance from its mooring, with a player on board, is a ship that the player took. */
    public static final double TAKE_DISTANCE = 12.0;
    /** Keys in the persistent data of a ship: the last player who hit it, and the game time of the hit. */
    private static final String HIT_BY_TAG = "folkhold_world:port_ship_hit_by";
    private static final String HIT_TIME_TAG = "folkhold_world:port_ship_hit_time";
    /** A ship that breaks at most this number of ticks after a hit of a player is a ship that the player broke. */
    private static final long HIT_TICKS = 100L;
    private static final int CHECK_TICKS = 20;

    private PortShips() {
    }

    /**
     * The ship of Small Ships of a port, or empty with no Small Ships.
     *
     * @param level the level
     * @return the ship, not in the level
     */
    static Optional<Boat> smallShip(ServerLevel level) {
        return SmallShips.create(level, 1, 0.0, 0.0, 0.0);
    }

    /**
     * Moors a ship at the end of a jetty, across the direction of the jetty.
     *
     * @param level the level
     * @param end   the middle of the last row of the jetty, at the level of the deck
     * @param out   the direction of the jetty, out over the water
     * @param ships makes the ship, or gives empty with no ship
     * @return true if the ship is in the level
     */
    public static boolean moor(WorldGenLevel level, BlockPos end, Direction out,
            Function<ServerLevel, Optional<Boat>> ships) {
        BlockPos middle = end.relative(out, DISTANCE);
        Direction along = out.getClockWise();
        Optional<Integer> top = MooredBoats.waterTop(level, middle.getX(), end.getY(), middle.getZ());
        if (top.isEmpty()) {
            return false;
        }
        for (int a = -HALF_LENGTH; a <= HALF_LENGTH; a++) {
            for (int b = -HALF_WIDTH; b <= HALF_WIDTH; b++) {
                BlockPos hull = middle.relative(along, a).relative(out, b);
                if (!MooredBoats.waterTop(level, hull.getX(), end.getY(), hull.getZ()).equals(top)) {
                    return false;
                }
            }
        }
        Optional<Boat> made = ships.apply(level.getLevel());
        if (made.isEmpty()) {
            return false;
        }
        Boat ship = made.get();
        ship.snapTo(middle.getX() + 0.5, top.get() + 1.0, middle.getZ() + 0.5, along.toYRot(), 0.0F);
        ship.getPersistentData().store(MOORING_TAG, BlockPos.CODEC, end);
        return level.addFreshEntity(ship);
    }

    /**
     * The mooring of a ship that belongs to a village.
     *
     * @param entity the entity
     * @return the position of the end of the jetty, or empty for another entity
     */
    public static Optional<BlockPos> mooring(Entity entity) {
        return entity.getPersistentData().read(MOORING_TAG, BlockPos.CODEC);
    }

    /** The active settlement of the village of a mooring. */
    private static Optional<Settlement> owner(ServerLevel level, BlockPos mooring) {
        Optional<Settlement> ofHeart = VillageHearts.findAt(level, mooring).map(level::getBlockEntity)
                .filter(VillageHeartBlockEntity.class::isInstance).map(VillageHeartBlockEntity.class::cast)
                .flatMap(heart -> Settlements.of(level.getServer(), heart));
        return ofHeart.or(() -> nearest(level.getServer(), mooring)).filter(Settlement::isActive);
    }

    /** The settlement nearest to a position in the radius of the largest village, when its heart is not loaded. */
    private static Optional<Settlement> nearest(MinecraftServer server, BlockPos pos) {
        long reach = WorldConfig.VILLAGE_RADIUS.get() + (long) PortPiece.REACH;
        return SettlementData.get(server).registry().all().stream()
                .filter(settlement -> settlement.distanceSquared(pos.getX(), pos.getZ()) <= reach * reach)
                .min((a, b) -> Long.compare(a.distanceSquared(pos.getX(), pos.getZ()),
                        b.distanceSquared(pos.getX(), pos.getZ())));
    }

    /** A player gets into a moored ship: the player gets a warning with the loss of reputation. */
    public static void onMount(EntityMountEvent event) {
        if (!event.isMounting() || !(event.getEntityMounting() instanceof ServerPlayer player)
                || player.getAbilities().instabuild) {
            return;
        }
        mooring(event.getEntityBeingMounted()).flatMap(mooring -> owner(player.level(), mooring))
                .ifPresent(village -> Notices.warn(player, "port_ship",
                        Component.translatable("message.folkhold_world.port_ship", village.name()),
                        Component.translatable("message.folkhold_world.port_ship.details",
                                -WorldConfig.REPUTATION_TAKE_SHIP.get())));
    }

    /** Checks each second the ships with a player on board. */
    public static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % CHECK_TICKS != 0) {
            return;
        }
        event.getServer().getPlayerList().getPlayers().forEach(PortShips::check);
    }

    /**
     * Applies the loss of reputation when the ship of a player is away from its mooring.
     *
     * @param player the player
     */
    public static void check(ServerPlayer player) {
        Entity ship = player.getVehicle();
        if (ship == null) {
            return;
        }
        Optional<BlockPos> mooring = mooring(ship);
        if (mooring.isPresent() && ship.distanceToSqr(mooring.get().getCenter()) > TAKE_DISTANCE * TAKE_DISTANCE) {
            take(player, ship, mooring.get());
        }
    }

    /** Keeps the last player who hit a moored ship: a break of the ship then counts for this player. */
    public static void onAttack(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && mooring(event.getTarget()).isPresent()) {
            CompoundTag data = event.getTarget().getPersistentData();
            data.store(HIT_BY_TAG, UUIDUtil.CODEC, player.getUUID());
            data.putLong(HIT_TIME_TAG, player.level().getGameTime());
        }
    }

    /** A moored ship breaks: the player who hit it just before takes it. */
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        Entity ship = event.getEntity();
        if (!(event.getLevel() instanceof ServerLevel level) || ship.getRemovalReason() == null
                || !ship.getRemovalReason().shouldDestroy()) {
            return;
        }
        Optional<BlockPos> mooring = mooring(ship);
        Optional<UUID> hitBy = ship.getPersistentData().read(HIT_BY_TAG, UUIDUtil.CODEC);
        long age = level.getGameTime() - ship.getPersistentData().getLongOr(HIT_TIME_TAG, 0L);
        if (mooring.isPresent() && age <= HIT_TICKS) {
            hitBy.map(level.getServer().getPlayerList()::getPlayer)
                    .ifPresent(player -> take(player, ship, mooring.get()));
        }
    }

    /** The player takes the ship: the ship leaves its village, and the player loses reputation once. */
    private static void take(ServerPlayer player, Entity ship, BlockPos mooring) {
        ship.getPersistentData().remove(MOORING_TAG);
        Optional<Settlement> village = owner((ServerLevel) ship.level(), mooring);
        int change = WorldConfig.REPUTATION_TAKE_SHIP.get();
        if (village.isEmpty() || change == 0 || player.getAbilities().instabuild) {
            return;
        }
        Reputations.apply(ship.level().getServer(), player, village.get().factionId(), village.get().id(), change);
        Notices.send(player, Component.translatable("message.folkhold_world.port_ship_taken", village.get().name()),
                Component.translatable("message.folkhold_world.port_ship_taken.details", -change), Notices.Tone.BAD);
    }
}
