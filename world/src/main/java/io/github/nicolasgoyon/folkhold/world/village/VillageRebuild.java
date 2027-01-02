package io.github.nicolasgoyon.folkhold.world.village;

import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlock;
import io.github.nicolasgoyon.folkhold.core.sim.economy.JobPosts;
import io.github.nicolasgoyon.folkhold.core.sim.economy.JobSkills;
import io.github.nicolasgoyon.folkhold.core.sim.faction.FactionSpec;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.core.sim.village.BuildingRebuild;
import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.construction.BuilderSite;
import io.github.nicolasgoyon.folkhold.world.construction.BuilderSites;
import io.github.nicolasgoyon.folkhold.world.construction.ConstructionTargets;
import io.github.nicolasgoyon.folkhold.world.construction.GhostPlacement;
import io.github.nicolasgoyon.folkhold.world.faction.FactionVisuals;
import io.github.nicolasgoyon.folkhold.world.level.ReadyChunks;
import io.github.nicolasgoyon.folkhold.world.registry.ModProfessions;
import io.github.nicolasgoyon.folkhold.world.settlement.SettlementData;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingMeta;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingPools;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillagePlanVersion;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;


/**
 * The rebuild of the villages of an old world: the builders replace the homes and the house-workshops of the first set
 * of buildings with buildings of the catalogue, one at a time (see {@link BuildingRebuild}).
 *
 * <ul>
 *   <li>The setting {@code construction.rebuild} starts it: false by default. It applies in a world of an earlier plan
 *       version than {@link PlanVersion#LATEST}.</li>
 *   <li>The first set is the buildings with an id in the folder {@value #FIRST_SET}. A cliff house stays: its back is
 *       the rock. The other buildings (the market, the bank, the storehouse) stay too.</li>
 *   <li>The new building comes from the pools of the houses and of the jobs of a new village of the same style, biome
 *       and culture, with their weights. It has the same use, tier, footprint and entrance. Thus the streets, the
 *       plots and the walls do not change.</li>
 *   <li>The homes come before the house-workshops. Then the lowest tier comes first, then the nearest building to the
 *       heart.</li>
 *   <li>A building stays when it has a thing of a player: a block, an item in a container, an entity on a wall, an
 *       armor stand, a vehicle, an animal or the respawn point of a player (see {@link #isUntouched}). It also stays
 *       with a block of a player next to it: a room against its wall, or a torch on its wall. A house-workshop with a
 *       pen stays: its animals live there.</li>
 *   <li>A house-workshop stays when its post has another job than its building file: its job sign was changed.</li>
 *   <li>The site uses no materials (see {@link BuilderSites#startReplacement}). Thus no house stays open while its
 *       site waits for materials.</li>
 *   <li>The posts of the new house-workshop get the skill of the posts of the old one.</li>
 *   <li>The village is calm. It has no site, or one repair that waits for materials: the builders do the rebuild
 *       before it. A building with a block in this repair stays for now. The heart checks the rebuild after all the
 *       other work of the builders. The next rebuild waits for the days of {@code construction.rebuildDelayDays}.</li>
 * </ul>
 */
public final class VillageRebuild {
    /** The folder of the building files of the first set. */
    private static final String FIRST_SET = "village/";
    /** The pools of the buildings of the catalogue that take the place of an old building. */
    private static final List<String> POOLS = List.of("houses", "jobs");
    /** A block of a player at this distance from a building keeps the building. */
    private static final int MARGIN = 1;
    /** The pool of the houses against a cliff. */
    private static final String CLIFF_HOUSES = "cliff_houses";

    private VillageRebuild() {
    }

    /**
     * A building of a village that can get a new building.
     *
     * @param piece the piece of the old building
     * @param old   the building file of the old building
     * @param next  the template of the new building
     */
    public record Candidate(VillageReference.Piece piece, BuildingMeta old, Identifier next) {
    }

    /**
     * Starts the rebuild of one building of a village.
     *
     * @param level the level
     * @param heart the village heart
     * @return the construction site, or empty with no rebuild
     */
    public static Optional<BuilderSite> check(ServerLevel level, VillageHeartBlockEntity heart) {
        BlockPos heartPos = heart.getBlockPos();
        long delay = (long) WorldConfig.CONSTRUCTION_REBUILD_DELAY_DAYS.get() * SharedConstants.TICKS_PER_GAME_DAY;
        if (!WorldConfig.CONSTRUCTION_REBUILD.get() || VillagePlanVersion.atLeast(PlanVersion.LATEST)
                || !BuildingRebuild.isDue(heart.lastRebuildTick(), level.getGameTime(), delay)
                || heart.getAlertState() != AlertState.CALM || !areBuildersFree(level, heartPos)
                || VillageFolk.of(level, heartPos, ModProfessions.BUILDER.get()).isEmpty()) {
            return Optional.empty();
        }
        Optional<Settlement> settlement = Settlements.of(level.getServer(), heart).filter(Settlement::isActive);
        Optional<VillageReference> reference = heart.repairReference(level);
        if (settlement.isEmpty() || reference.isEmpty()) {
            return Optional.empty();
        }
        for (Candidate candidate : candidates(level, heartPos, settlement.get(), reference.get())) {
            Optional<BuilderSite> site = start(level, heart, settlement.get(), candidate);
            if (site.isPresent()) {
                return site;
            }
        }
        return Optional.empty();
    }

    /**
     * True if the builders can start a rebuild: the village has no site, or one repair that waits for materials. A
     * large repair of an old village can wait for many days.
     */
    private static boolean areBuildersFree(ServerLevel level, BlockPos heart) {
        List<BuilderSite> sites = BuilderSites.of(level, heart);
        return sites.isEmpty() || (sites.size() == 1 && sites.getFirst().isRepair()
                && sites.getFirst().status() == BuilderSite.Status.MATERIALS);
    }

    /** True if a site repairs a block in a box: its plan has the blocks of the old building. */
    private static boolean isInRepair(ServerLevel level, BlockPos heart, BoundingBox box) {
        return BuilderSites.of(level, heart).stream().flatMap(site -> site.repairPositions().stream())
                .anyMatch(box::isInside);
    }

    /**
     * The buildings of a village that can get a new building, in the order of the work. The method reads no block of
     * the level.
     *
     * @param level      the level
     * @param heart      the position of the village heart
     * @param settlement the settlement of the village
     * @param reference  the reference of the village structure
     * @return the buildings
     */
    public static List<Candidate> candidates(ServerLevel level, BlockPos heart, Settlement settlement,
            VillageReference reference) {
        Optional<BuildingPools.Variant> variant = reference.homes().flatMap(BuildingPools.Variant::of);
        if (variant.isEmpty()) {
            return List.of();
        }
        Optional<String> culture = FactionVisuals.faction(level.getServer(), settlement.factionId())
                .map(FactionSpec::cultureId);
        Map<Identifier, List<BuildingRebuild.Choice<Identifier>>> choices = new HashMap<>();
        List<Candidate> found = new ArrayList<>();
        for (VillageReference.Piece piece : reference.pieces()) {
            Optional<BuildingMeta> old = BuildingCatalogue.buildingOfTemplate(piece.template());
            if (old.isEmpty()) {
                continue;
            }
            long seed = Settlements.seed(settlement.id()) ^ piece.origin().asLong();
            BuildingRebuild.pick(choices.computeIfAbsent(old.get().id(), id -> choices(old.get(), variant.get(),
                    culture)), seed).ifPresent(next -> found.add(new Candidate(piece, old.get(), next)));
        }
        found.sort(Comparator.<Candidate>comparingInt(candidate -> candidate.old().job().isPresent() ? 1 : 0)
                .thenComparingInt(candidate -> candidate.old().tier())
                .thenComparingDouble(candidate -> candidate.piece().origin().distSqr(heart)));
        return found;
    }

    /** True for a home or a house-workshop of the first set, with a street entrance and with no pen. */
    private static boolean isOfFirstSet(BuildingMeta meta) {
        return meta.id().getNamespace().equals(FolkholdWorld.MOD_ID) && meta.id().getPath().startsWith(FIRST_SET)
                && meta.beds() > 0 && meta.entrance().isPresent() && !meta.pools().containsKey(CLIFF_HOUSES)
                && meta.job().filter(VillagePens::hasPen).isEmpty();
    }

    /**
     * The templates that can take the place of an old building, with their weights. The weight of a building of a
     * higher tier is the weight of its tier 1.
     *
     * @param old     the old building
     * @param variant the style and the biome variant of the village
     * @param culture the culture of the village, or empty
     * @return the templates, in the order of the ids of their buildings: empty for a building that stays
     */
    public static List<BuildingRebuild.Choice<Identifier>> choices(BuildingMeta old, BuildingPools.Variant variant,
            Optional<String> culture) {
        if (!isOfFirstSet(old)) {
            return List.of();
        }
        List<BuildingMeta> buildings = BuildingCatalogue.all().values().stream()
                .filter(meta -> meta.isFor(variant.style(), culture)).toList();
        Set<Identifier> replaced = new HashSet<>();
        Map<Identifier, BuildingMeta> byStructure = new HashMap<>();
        for (BuildingMeta meta : buildings) {
            meta.replaces().ifPresent(replaced::add);
            byStructure.put(meta.structure(), meta);
        }
        List<BuildingRebuild.Choice<Identifier>> choices = new ArrayList<>();
        for (BuildingMeta first : buildings) {
            int weight = POOLS.stream().mapToInt(pool -> first.pools().getOrDefault(pool, 0)).sum();
            if (first.tier() != 1 || weight <= 0 || replaced.contains(first.id())
                    || first.id().getPath().startsWith(FIRST_SET)) {
                continue;
            }
            BuildingMeta meta = old.tier() == 1 ? first
                    : Optional.ofNullable(first.steps().get(old.tier())).map(byStructure::get).orElse(null);
            // The builders place the template as it is: a building with a palette needs a template of the biome.
            if (meta != null && meta.entrance().isPresent() && BuildingRebuild.fits(shape(old), shape(meta))
                    && (variant.variant().isEmpty() || meta.palette().isEmpty()
                            || meta.variants().containsKey(variant.variant().get()))) {
                choices.add(new BuildingRebuild.Choice<>(
                        BuildingCatalogue.template(meta.structure(variant.variant())), weight));
            }
        }
        return choices;
    }

    private static BuildingRebuild.Shape shape(BuildingMeta meta) {
        BuildingMeta.Entrance entrance = meta.entrance().orElseThrow();
        return new BuildingRebuild.Shape(meta.type(), meta.job(), meta.tier(), meta.beds(), meta.width(), meta.depth(),
                meta.groundY(), new BuildingRebuild.Entrance(entrance.pos().getX(), entrance.pos().getY(),
                        entrance.pos().getZ(), entrance.side().getName()));
    }

    /** Starts the site of a building, or gives no site when the building stays for now. */
    private static Optional<BuilderSite> start(ServerLevel level, VillageHeartBlockEntity heart, Settlement settlement,
            Candidate candidate) {
        BlockPos heartPos = heart.getBlockPos();
        VillageReference.Piece piece = candidate.piece();
        Optional<StructureTemplate> old = level.getStructureManager().get(piece.template());
        Optional<StructureTemplate> next = level.getStructureManager().get(candidate.next());
        if (old.isEmpty() || next.isEmpty()) {
            return Optional.empty();
        }
        BoundingBox oldBox = GhostPlacement.box(old.get().getSize(), piece.rotation(), Mirror.NONE, piece.origin());
        BoundingBox newBox = GhostPlacement.box(next.get().getSize(), piece.rotation(), Mirror.NONE, piece.origin());
        BoundingBox box = BoundingBox.encapsulatingBoxes(List.of(oldBox, newBox)).orElseThrow();
        List<JobPosts.Post> posts = settlement.jobPosts().orElse(List.of()).stream()
                .filter(post -> oldBox.isInside(new BlockPos(post.x(), post.y(), post.z())))
                .sorted(Comparator.comparingInt(JobPosts.Post::y)).toList();
        if (posts.stream().anyMatch(post -> !candidate.old().job().equals(Optional.of(post.jobId())))
                || !ReadyChunks.isAreaReady(level, box.minX(), box.minZ(), box.maxX(), box.maxZ())
                || isInRepair(level, heartPos, box) || !isUntouched(level, heartPos, box)
                || hasUnknownBlock(level, heartPos, piece)) {
            return Optional.empty();
        }
        List<BlockPos> signs = new ArrayList<>();
        StructurePlaceSettings settings = GhostPlacement.settings(piece.rotation(), Mirror.NONE);
        for (ConstructionTargets.TemplateBlock block : ConstructionTargets.templateBlocks(level, next.get())) {
            if (JobSignBlock.isJobSign(block.state())) {
                signs.add(StructureTemplate.calculateRelativePosition(settings, block.pos()).offset(piece.origin()));
            }
        }
        FolkholdWorld.LOGGER.debug("Village {}: {} takes the place of {} at {}", heartPos, candidate.next(),
                piece.template(), piece.origin());
        moveSkills(level, settlement, posts, signs);
        heart.addGrownHome(new VillageReference.Piece(candidate.next(), piece.origin(), piece.rotation()));
        heart.setLastRebuildTick(level.getGameTime());
        return Optional.of(BuilderSites.startReplacement(level, candidate.next(), piece.origin(), piece.rotation(),
                heartPos, Math.max(0, oldBox.maxY() - newBox.maxY())));
    }

    /** Gives the skill of the posts of an old building to the job signs of its new building, from the lowest one. */
    private static void moveSkills(ServerLevel level, Settlement settlement, List<JobPosts.Post> posts,
            List<BlockPos> signs) {
        signs.sort(Comparator.comparingInt(BlockPos::getY));
        // All the values come first: a sign of the new building can be at the position of another old sign.
        List<Integer> experience = posts.stream().map(settlement.jobSkills()::experience).toList();
        for (int i = 0; i < Math.min(posts.size(), signs.size()); i++) {
            BlockPos sign = signs.get(i);
            settlement.jobSkills().set(new JobSkills.Place(sign.getX(), sign.getY(), sign.getZ()),
                    posts.get(i).jobId(), experience.get(i));
        }
        if (!posts.isEmpty()) {
            SettlementData.get(level.getServer()).setDirty();
        }
    }

    /**
     * True if a building has no thing of a player.
     *
     * <ul>
     *   <li>In its box: no container with items or with loot, no lectern with a book, no campfire with food, no armor
     *       stand, no vehicle, no animal of a player, and no respawn point of a connected player. An animal of a
     *       player is tamed, named, saddled, leashed or ridden.</li>
     *   <li>In its box and at {@value #MARGIN} block around it: no block of a player and no entity on a wall. A torch
     *       on the outer side of a wall falls when the wall goes, and a room of a player can use the wall.</li>
     * </ul>
     *
     * @param level the level
     * @param heart the position of the village heart
     * @param box   the box of the building
     * @return true if the builders can remove the building
     */
    public static boolean isUntouched(ServerLevel level, BlockPos heart, BoundingBox box) {
        VillageRepairData data = VillageRepairData.get(level);
        BoundingBox around = box.inflatedBy(MARGIN);
        for (BlockPos pos : BlockPos.betweenClosed(around.minX(), around.minY(), around.minZ(), around.maxX(),
                around.maxY(), around.maxZ())) {
            if (data.isPlayerBlock(heart, pos) || (box.isInside(pos) && hasItems(level.getBlockEntity(pos)))) {
                return false;
            }
        }
        return level.getServer().getPlayerList().getPlayers().stream()
                .noneMatch(player -> isRespawnPoint(level, box, player.getRespawnConfig()))
                && level.getEntitiesOfClass(Entity.class, AABB.of(box), VillageRebuild::isOfPlayer).isEmpty()
                && level.getEntitiesOfClass(BlockAttachedEntity.class, AABB.of(around)).isEmpty();
    }

    /**
     * True if a respawn point is in a box.
     *
     * @param level   the level of the box
     * @param box     the box
     * @param respawn the respawn point of a player, or null
     * @return true if the player comes back in the box
     */
    public static boolean isRespawnPoint(ServerLevel level, BoundingBox box,
            @Nullable ServerPlayer.RespawnConfig respawn) {
        return respawn != null && respawn.respawnData().dimension().equals(level.dimension())
                && box.isInside(respawn.respawnData().pos());
    }

    /**
     * True if an old building has a block in the place of the air of its template, and the repairs keep this block (see
     * {@link TemplateChanges}). The block comes from another template or from a player: the data does not tell, thus
     * the building stays.
     */
    private static boolean hasUnknownBlock(ServerLevel level, BlockPos heart, VillageReference.Piece piece) {
        VillageRepairData data = VillageRepairData.get(level);
        return VillageRepairs.expectedBlocks(level, new VillageReference(List.of(piece))).entrySet().stream()
                .anyMatch(block -> block.getValue().isAir() && data.isOldBlock(heart, block.getKey())
                        && !level.getBlockState(block.getKey()).isAir());
    }

    private static boolean hasItems(BlockEntity blockEntity) {
        if (blockEntity instanceof RandomizableContainer loot && loot.getLootTable() != null) {
            // The check of the items makes the loot: a container with a loot table counts as a container with items.
            return true;
        }
        return switch (blockEntity) {
            case Container container -> !container.isEmpty();
            case LecternBlockEntity lectern -> lectern.hasBook();
            case CampfireBlockEntity campfire -> campfire.getItems().stream().anyMatch(stack -> !stack.isEmpty());
            case null, default -> false;
        };
    }

    private static boolean isOfPlayer(Entity entity) {
        return entity instanceof BlockAttachedEntity || entity instanceof ArmorStand || entity instanceof VehicleEntity
                || (entity instanceof Animal animal && isOfPlayer(animal));
    }

    /**
     * True if an animal has a sign of a player. The other animals are the animals of the world and of the village: the
     * builders move them out of their way.
     */
    private static boolean isOfPlayer(Animal animal) {
        return animal.hasCustomName() || animal.isLeashed() || animal.isSaddled() || animal.isVehicle()
                || (animal instanceof TamableAnimal pet && pet.isTame())
                || (animal instanceof AbstractHorse horse && horse.isTamed());
    }
}
