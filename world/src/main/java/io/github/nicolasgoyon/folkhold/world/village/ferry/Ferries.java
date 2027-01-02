package io.github.nicolasgoyon.folkhold.world.village.ferry;

import io.github.nicolasgoyon.folkhold.core.sim.reputation.ReputationTier;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.core.sim.village.WaterRoute;
import io.github.nicolasgoyon.folkhold.world.CountedText;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.faction.Reputations;
import io.github.nicolasgoyon.folkhold.world.level.ReadyChunks;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.VillageHearts;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.WallGates;
import io.github.nicolasgoyon.folkhold.world.village.structure.MooredBoats;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The ferries of the villages: a boat with a ferryman carries a player between 2 piers of a village.
 *
 * <ul>
 *   <li>A village has one ferry when 2 of its piers are on the same water, with a route over the water between them
 *       (see {@link WaterRoute}). The ferry serves the 2 piers that are the farthest from each other. A pier can be a
 *       port.
 *       </li>
 *   <li>The ferry is present when a player is near one of the 2 piers. It is not in the save of the world: a ferry that
 *       loads from a save does not join the level.</li>
 *   <li>A player clicks the ferry or the ferryman to get the price, and clicks again to pay and to get on board. A good
 *       reputation gives a lower price (see {@link #price}). The ferryman refuses an enemy of the village.</li>
 *   <li>One player gets on board at a time. The ferry takes no mob and no other player.</li>
 *   <li>At the other pier, the player gets out onto the deck. A ferry with no passenger goes to the other pier when a
 *       player waits there.</li>
 *   <li>A player cannot hurt the ferryman, and cannot break or steer the ferry.</li>
 * </ul>
 */
public final class Ferries {
    /** Key in the persistent data of the boat and of the ferryman: the position of the heart of their village. */
    public static final String FERRY_TAG = "folkhold_world:ferry";
    /** Speed of the ferry, in blocks per tick. */
    static final double SPEED = 0.3;
    /** The ferry is present when a player is at this distance or less from one of its piers, in blocks. */
    private static final double PRESENCE = 96.0;
    /** The search of the piers of a village starts when a player is at this distance or less from its heart. */
    private static final double VILLAGE_DISTANCE = 256.0;
    /** The ferry goes to the other pier when a player waits at this distance or less from its end, in blocks. */
    private static final double CALL_DISTANCE = 6.0;
    /** The ferry is at a point of its route at this distance or less, in blocks. */
    private static final double POINT_DISTANCE = 0.8;
    /** A ferry at a pier farther than this distance from its berth goes back to it, in blocks. */
    private static final double DRIFT = 0.5;
    /** After this time with no progress, the ferry moves to the next point of its route. */
    private static final int STUCK_TICKS = 60;
    private static final double MIN_PROGRESS = 0.5;
    /** The time between 2 checks of the villages. */
    private static final int CHECK_TICKS = 20;
    /** The time between 2 searches of a route for a village with no ferry. */
    private static final int SEARCH_TICKS = 600;
    /** The largest number of cells of the search of a route. */
    private static final int MAX_CELLS = 40000;
    /** The time in which the player can confirm the price. */
    private static final int OFFER_TICKS = 200;

    /** The ferries that are present, by the position of the heart. Not saved. */
    private static final Map<BlockPos, Ferry> FERRIES = new HashMap<>();
    /** The boats and the ferrymen of the ferries. Not saved. */
    private static final Set<UUID> ENTITIES = new HashSet<>();
    /** The game time of the next search of a route, by the position of the heart. Not saved. */
    private static final Map<BlockPos, Long> NEXT_SEARCH = new HashMap<>();
    /** The prices that the ferrymen gave, by player. Not saved. */
    private static final Map<UUID, Offer> OFFERS = new HashMap<>();

    /** A price that a ferryman gave to a player. */
    private record Offer(BlockPos heart, int price, long end) {
    }

    /** The 2 piers of a ferry, with the route from the first one to the second one. */
    private record Line(List<FerryLanding> landings, List<WaterRoute.Point> route) {
    }

    /** One ferry. */
    private static final class Ferry {
        private final Line line;
        private final List<BoundingBox> piers;
        private final UUID boat;
        private final UUID ferryman;
        /** The landing of the ferry: 0 or 1. During a crossing, the landing that the ferry goes to. */
        private int landing;
        /** The number of points of the route that the ferry passed in the crossing, or -1 at a pier. */
        private int passed = -1;
        private double best;
        private int stuckTicks;
        private Optional<UUID> passenger = Optional.empty();

        private Ferry(Line line, List<BoundingBox> piers, UUID boat, UUID ferryman, int landing) {
            this.line = line;
            this.piers = List.copyOf(piers);
            this.boat = boat;
            this.ferryman = ferryman;
            this.landing = landing;
        }

        private boolean isCrossing() {
            return passed >= 0;
        }

        /** The next point of the crossing. */
        private WaterRoute.Point next() {
            List<WaterRoute.Point> route = line.route();
            return route.get(landing == 1 ? passed : route.size() - 1 - passed);
        }

        private void depart() {
            landing = 1 - landing;
            passed = 1;
            best = Double.MAX_VALUE;
            stuckTicks = 0;
        }
    }

    private Ferries() {
    }

    /**
     * The price of a crossing for a reputation tier: the price of the config, 3/4 of it for a friend and 1/2 of it for
     * an ally. It is 1 emerald or more, or 0 when the price of the config is 0.
     *
     * @param tier the tier of the player in the village
     * @return the price in emeralds
     */
    public static int price(ReputationTier tier) {
        int base = WorldConfig.FERRY_PRICE.get();
        int price = switch (tier) {
            case ALLY -> base / 2;
            case FRIEND -> base * 3 / 4;
            default -> base;
        };
        return Math.max(Math.min(base, 1), price);
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        ServerLevel level = event.getServer().overworld();
        for (Map.Entry<BlockPos, Ferry> entry : List.copyOf(FERRIES.entrySet())) {
            tick(level, entry.getKey(), entry.getValue());
        }
        if (event.getServer().getTickCount() % CHECK_TICKS == 0) {
            OFFERS.values().removeIf(offer -> offer.end() < level.getGameTime());
            VillageHearts.registered(level).forEach(heart -> check(level, heart));
        }
    }

    /** Opens the ferry of a village with a player near its piers. */
    private static void check(ServerLevel level, BlockPos heart) {
        if (FERRIES.containsKey(heart) || NEXT_SEARCH.getOrDefault(heart, 0L) > level.getGameTime()) {
            return;
        }
        if (level.players().stream().noneMatch(player -> !player.isSpectator()
                && heart.distToCenterSqr(player.position()) <= VILLAGE_DISTANCE * VILLAGE_DISTANCE)) {
            return;
        }
        List<BoundingBox> piers = piers(level, heart);
        if (piers.size() >= 2 && piers.stream().noneMatch(pier -> isPlayerNear(level, pier.getCenter()))) {
            return;
        }
        NEXT_SEARCH.put(heart, level.getGameTime() + SEARCH_TICKS);
        if (piers.size() < 2 || !isActive(level, heart)) {
            return;
        }
        open(level, heart, piers);
    }

    private static List<BoundingBox> piers(ServerLevel level, BlockPos heart) {
        return heart(level, heart).flatMap(entity -> entity.repairReference(level)).map(VillageReference::piers)
                .orElse(List.of());
    }

    private static Optional<VillageHeartBlockEntity> heart(ServerLevel level, BlockPos heart) {
        return ReadyChunks.isReady(level, heart)
                && level.getBlockEntity(heart) instanceof VillageHeartBlockEntity entity
                ? Optional.of(entity) : Optional.empty();
    }

    private static Optional<Settlement> settlement(ServerLevel level, BlockPos heart) {
        return heart(level, heart).flatMap(entity -> Settlements.of(level.getServer(), entity));
    }

    private static boolean isActive(ServerLevel level, BlockPos heart) {
        return settlement(level, heart).filter(Settlement::isActive).isPresent();
    }

    private static boolean isPlayerNear(ServerLevel level, BlockPos pos) {
        return level.players().stream().anyMatch(player -> !player.isSpectator()
                && player.distanceToSqr(pos.getX() + 0.5, player.getY(), pos.getZ() + 0.5) <= PRESENCE * PRESENCE);
    }

    /**
     * Opens a ferry between 2 of the piers of a village.
     *
     * @param level the level
     * @param heart the position of the heart of the village
     * @param piers the boxes of the piers and of the ports
     * @return the boat of the ferry, or empty when no 2 piers have a route between them
     */
    public static Optional<AbstractBoat> open(ServerLevel level, BlockPos heart, List<BoundingBox> piers) {
        Optional<Line> line = line(level, heart, piers);
        if (line.isEmpty()) {
            return Optional.empty();
        }
        List<FerryLanding> landings = line.get().landings();
        int start = nearestPlayer(level, landings.get(0)) <= nearestPlayer(level, landings.get(1)) ? 0 : 1;
        FerryLanding landing = landings.get(start);
        BlockPos berth = landing.berth();
        AbstractBoat boat = MooredBoats.type(level.getBlockState(landing.deck()).getBlock())
                .create(level, EntitySpawnReason.EVENT);
        Villager ferryman = EntityType.VILLAGER.create(level, EntitySpawnReason.EVENT);
        if (boat == null || ferryman == null) {
            return Optional.empty();
        }
        boat.snapTo(berth.getX() + 0.5, berth.getY() + 1.0, berth.getZ() + 0.5,
                landing.out().getClockWise().toYRot(), 0.0F);
        ferryman.snapTo(boat.position());
        ferryman.setVillagerData(ferryman.getVillagerData()
                .withType(BuiltInRegistries.VILLAGER_TYPE.getOrThrow(VillagerType.byBiome(level.getBiome(berth))))
                .withProfession(level.registryAccess(), VillagerProfession.FISHERMAN));
        ferryman.setCustomName(Component.translatable("entity.folkhold_world.ferryman"));
        ferryman.setNoAi(true);
        for (Entity entity : List.of(boat, ferryman)) {
            entity.setInvulnerable(true);
            entity.getPersistentData().store(FERRY_TAG, BlockPos.CODEC, heart);
            ENTITIES.add(entity.getUUID());
        }
        Ferry ferry = new Ferry(line.get(), piers, boat.getUUID(), ferryman.getUUID(), start);
        FERRIES.put(heart.immutable(), ferry);
        if (!level.addFreshEntity(boat) || !level.addFreshEntity(ferryman) || !ferryman.startRiding(boat, true, true)) {
            close(level, heart);
            return Optional.empty();
        }
        return Optional.of(boat);
    }

    /** The 2 landings that are the farthest from each other with a route between them. */
    private static Optional<Line> line(ServerLevel level, BlockPos heart, List<BoundingBox> piers) {
        List<FerryLanding> landings = new ArrayList<>();
        WallGates gates = heart(level, heart).map(entity -> entity.wallGates(level)).orElse(WallGates.NONE);
        piers.forEach(pier -> FerryLanding.of(level, heart, gates, pier).ifPresent(landings::add));
        List<List<FerryLanding>> pairs = new ArrayList<>();
        for (int i = 0; i < landings.size(); i++) {
            for (int j = i + 1; j < landings.size(); j++) {
                pairs.add(List.of(landings.get(i), landings.get(j)));
            }
        }
        pairs.sort(Comparator.comparingDouble(pair -> -pair.get(0).berth().distSqr(pair.get(1).berth())));
        for (List<FerryLanding> pair : pairs) {
            int waterY = pair.get(0).berth().getY();
            if (pair.get(1).berth().getY() != waterY) {
                continue;
            }
            Optional<Line> line = WaterRoute.find(pair.get(0).point(), pair.get(1).point(),
                    (x, z) -> FerryLanding.isFree(level, x, waterY, z), MAX_CELLS).map(route -> new Line(pair, route));
            if (line.isPresent()) {
                return line;
            }
        }
        return Optional.empty();
    }

    private static double nearestPlayer(ServerLevel level, FerryLanding landing) {
        return level.players().stream().filter(player -> !player.isSpectator())
                .mapToDouble(player -> player.distanceToSqr(landing.deck().getCenter())).min().orElse(Double.MAX_VALUE);
    }

    /** Removes the ferry of a village. A passenger gets out at the nearest pier. */
    private static void close(ServerLevel level, BlockPos heart) {
        Ferry ferry = FERRIES.remove(heart);
        if (ferry == null) {
            return;
        }
        passenger(level, ferry).ifPresent(player -> land(level, player, ferry.line.landings().stream()
                .min(Comparator.comparingDouble(landing -> player.distanceToSqr(landing.deck().getCenter())))
                .orElseThrow()));
        for (UUID id : List.of(ferry.ferryman, ferry.boat)) {
            ENTITIES.remove(id);
            Entity entity = level.getEntity(id);
            if (entity != null) {
                entity.discard();
            }
        }
    }

    /** The player on board. */
    private static Optional<ServerPlayer> passenger(ServerLevel level, Ferry ferry) {
        return ferry.passenger.map(level::getPlayerByUUID).filter(ServerPlayer.class::isInstance)
                .map(ServerPlayer.class::cast)
                .filter(player -> player.getVehicle() != null && player.getVehicle().getUUID().equals(ferry.boat));
    }

    private static void tick(ServerLevel level, BlockPos heart, Ferry ferry) {
        if (!(level.getEntity(ferry.boat) instanceof AbstractBoat boat)
                || !(level.getEntity(ferry.ferryman) instanceof Villager ferryman) || ferryman.getVehicle() != boat) {
            close(level, heart);
            return;
        }
        Optional<ServerPlayer> passenger = passenger(level, ferry);
        if (passenger.isEmpty()) {
            ferry.passenger = Optional.empty();
        }
        if (ferry.isCrossing()) {
            cross(level, ferry, boat, passenger);
            return;
        }
        BlockPos berth = ferry.line.landings().get(ferry.landing).berth();
        double dx = berth.getX() + 0.5 - boat.getX();
        double dz = berth.getZ() + 0.5 - boat.getZ();
        double drift = Math.hypot(dx, dz);
        double speed = drift > DRIFT ? 0.05 / drift : 0.0;
        boat.setDeltaMovement(dx * speed, boat.getDeltaMovement().y, dz * speed);
        if (level.getServer().getTickCount() % CHECK_TICKS != 0) {
            return;
        }
        List<BoundingBox> piers = piers(level, heart);
        if ((!piers.isEmpty() && !piers.equals(ferry.piers)) || !isActive(level, heart)
                || ferry.line.landings().stream().noneMatch(landing -> isPlayerNear(level, landing.deck()))) {
            close(level, heart);
            return;
        }
        if (!isWaiting(level, ferry.line.landings().get(ferry.landing))
                && isWaiting(level, ferry.line.landings().get(1 - ferry.landing))) {
            ferry.depart();
        }
    }

    /** True if a player waits at a landing. */
    private static boolean isWaiting(ServerLevel level, FerryLanding landing) {
        return nearestPlayer(level, landing) <= CALL_DISTANCE * CALL_DISTANCE;
    }

    /** Moves the ferry to the next point of its route, and ends the crossing at the last point. */
    private static void cross(ServerLevel level, Ferry ferry, AbstractBoat boat, Optional<ServerPlayer> passenger) {
        WaterRoute.Point point = ferry.next();
        double dx = point.x() + 0.5 - boat.getX();
        double dz = point.z() + 0.5 - boat.getZ();
        double distance = Math.hypot(dx, dz);
        if (distance < ferry.best - MIN_PROGRESS) {
            ferry.best = distance;
            ferry.stuckTicks = 0;
        } else {
            ferry.stuckTicks++;
        }
        if (ferry.stuckTicks > STUCK_TICKS && distance > POINT_DISTANCE) {
            boat.setPos(point.x() + 0.5, ferry.line.landings().get(0).berth().getY() + 1.0, point.z() + 0.5);
            distance = 0.0;
        }
        if (distance > POINT_DISTANCE) {
            // The forward direction of a boat is (-sin(yaw), cos(yaw)).
            boat.setYRot((float) Math.toDegrees(Math.atan2(-dx, dz)));
            boat.setDeltaMovement(dx / distance * SPEED, boat.getDeltaMovement().y, dz / distance * SPEED);
            return;
        }
        ferry.passed++;
        ferry.best = Double.MAX_VALUE;
        ferry.stuckTicks = 0;
        if (ferry.passed < ferry.line.route().size()) {
            return;
        }
        ferry.passed = -1;
        ferry.passenger = Optional.empty();
        FerryLanding landing = ferry.line.landings().get(ferry.landing);
        boat.setYRot(landing.out().getClockWise().toYRot());
        passenger.ifPresent(player -> land(level, player, landing));
    }

    /** Puts a passenger on the deck of a pier. */
    private static void land(ServerLevel level, ServerPlayer player, FerryLanding landing) {
        player.stopRiding();
        BlockPos deck = landing.deck();
        double top = level.getBlockState(deck).getCollisionShape(level, deck).max(Direction.Axis.Y);
        player.teleportTo(deck.getX() + 0.5, deck.getY() + Math.max(top, 0.0), deck.getZ() + 0.5);
    }

    /** A player clicks a ferry or a ferryman: the player gets the price, then pays and gets on board. */
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        Optional<BlockPos> heart = heartOf(event.getTarget());
        if (heart.isEmpty()) {
            return;
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        if (event.getHand() == InteractionHand.MAIN_HAND && event.getEntity() instanceof ServerPlayer player) {
            ask(player, heart.get());
        }
    }

    /** The answer of a ferryman to a player. */
    public enum Answer {
        /** No ferry, or the player rides already. */
        NONE,
        /** The ferry is on its way. */
        BUSY,
        /** The player is an enemy of the village. */
        REFUSES,
        /** The player gets the price. */
        PRICE,
        /** The player has too few emeralds. */
        POOR,
        /** The player is on board. */
        ABOARD
    }

    /**
     * A player asks a ferryman for a crossing. The player gets the price first, and pays with the second question.
     *
     * @param player the player
     * @param heart  the position of the heart of the village
     * @return the answer of the ferryman
     */
    public static Answer ask(ServerPlayer player, BlockPos heart) {
        ServerLevel level = player.level();
        Ferry ferry = FERRIES.get(heart);
        Optional<VillageHeartBlockEntity> village = heart(level, heart);
        if (ferry == null || village.isEmpty() || player.isPassenger()) {
            return Answer.NONE;
        }
        if (ferry.isCrossing()) {
            player.sendOverlayMessage(Component.translatable("message.folkhold_world.ferry_busy"));
            return Answer.BUSY;
        }
        ReputationTier tier = Reputations.tier(level.getServer(), player, village.get());
        if (tier.isHostile()) {
            answer(level, ferry, false);
            player.sendOverlayMessage(Component.translatable("message.folkhold_world.ferry_refuses"));
            return Answer.REFUSES;
        }
        int price = player.getAbilities().instabuild ? 0 : price(tier);
        Offer offer = OFFERS.get(player.getUUID());
        boolean confirmed = offer != null && offer.heart().equals(heart) && offer.price() == price
                && offer.end() >= level.getGameTime();
        if (price > 0 && !confirmed) {
            OFFERS.put(player.getUUID(), new Offer(heart, price, level.getGameTime() + OFFER_TICKS));
            player.sendOverlayMessage(Component.translatable(
                    CountedText.key("message.folkhold_world.ferry_price", price), price));
            return Answer.PRICE;
        }
        if (player.getInventory().countItem(Items.EMERALD) < price) {
            answer(level, ferry, false);
            player.sendOverlayMessage(Component.translatable(
                    CountedText.key("message.folkhold_world.ferry_poor", price), price));
            return Answer.POOR;
        }
        ferry.passenger = Optional.of(player.getUUID());
        if (!(level.getEntity(ferry.boat) instanceof AbstractBoat boat) || !player.startRiding(boat, true, true)) {
            ferry.passenger = Optional.empty();
            return Answer.NONE;
        }
        OFFERS.remove(player.getUUID());
        if (price > 0) {
            player.getInventory().clearOrCountMatchingItems((ItemStack stack) -> stack.is(Items.EMERALD), price,
                    player.inventoryMenu.getCraftSlots());
            player.inventoryMenu.broadcastChanges();
        }
        answer(level, ferry, true);
        ferry.depart();
        return Answer.ABOARD;
    }

    private static void answer(ServerLevel level, Ferry ferry, boolean yes) {
        if (level.getEntity(ferry.ferryman) instanceof Villager ferryman) {
            ferryman.playSound(yes ? SoundEvents.VILLAGER_YES : SoundEvents.VILLAGER_NO, 1.0F, 1.0F);
        }
    }

    /**
     * The village of a ferry or of a ferryman.
     *
     * @param entity the entity
     * @return the position of the heart, or empty for another entity
     */
    public static Optional<BlockPos> heartOf(Entity entity) {
        return entity.getPersistentData().read(FERRY_TAG, BlockPos.CODEC);
    }

    /** Only the ferryman and the player who paid get into a ferry. */
    public static void onMount(EntityMountEvent event) {
        if (!event.isMounting() || event.getLevel().isClientSide()) {
            return;
        }
        Optional<Ferry> ferry = heartOf(event.getEntityBeingMounted()).map(FERRIES::get);
        if (ferry.isPresent() && !event.getEntityMounting().getUUID().equals(ferry.get().ferryman)
                && !ferry.get().passenger.equals(Optional.of(event.getEntityMounting().getUUID()))) {
            event.setCanceled(true);
        }
    }

    /** A ferry or a ferryman of a save does not join the level. */
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && heartOf(event.getEntity()).isPresent()
                && !ENTITIES.contains(event.getEntity().getUUID())) {
            event.setCanceled(true);
        }
    }

    /** A player cannot hit a ferry or a ferryman. */
    public static void onAttack(AttackEntityEvent event) {
        if (heartOf(event.getTarget()).isPresent()) {
            event.setCanceled(true);
        }
    }

    /** A passenger who leaves the game gets out at the pier that the ferry goes to. */
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        OFFERS.remove(event.getEntity().getUUID());
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        for (Ferry ferry : FERRIES.values()) {
            if (passenger(player.level(), ferry).filter(player::equals).isPresent()) {
                ferry.passenger = Optional.empty();
                land(player.level(), player, ferry.line.landings().get(ferry.landing));
            }
        }
    }

    public static void onServerStopped(ServerStoppedEvent event) {
        FERRIES.clear();
        ENTITIES.clear();
        NEXT_SEARCH.clear();
        OFFERS.clear();
    }
}
