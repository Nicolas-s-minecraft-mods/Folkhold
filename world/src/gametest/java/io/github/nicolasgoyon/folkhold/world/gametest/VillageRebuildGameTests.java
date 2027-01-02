package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.economy.JobPosts;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.core.sim.village.BuildingRebuild;
import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.construction.BuilderSite;
import io.github.nicolasgoyon.folkhold.world.construction.BuilderSites;
import io.github.nicolasgoyon.folkhold.world.construction.ConstructionRun;
import io.github.nicolasgoyon.folkhold.world.construction.GhostPlacement;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.RepairRules;
import io.github.nicolasgoyon.folkhold.world.village.VillageFolk;
import io.github.nicolasgoyon.folkhold.world.village.VillageRebuild;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.VillageRepairData;
import io.github.nicolasgoyon.folkhold.world.village.VillageRepairs;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingMeta;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingPools;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillagePlanVersion;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;

/** The rebuild of the villages of an old world (see {@link VillageRebuild}). */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class VillageRebuildGameTests {
    private static final int SIZE = 32;
    private static final BlockPos HEART = new BlockPos(8, 1, 8);
    private static final BlockPos STAFF_BEDS = new BlockPos(1, 1, 1);
    private static final BlockPos HOUSE = new BlockPos(18, 1, 10);
    private static final BlockPos SECOND_HOUSE = new BlockPos(3, 1, 18);
    private static final Identifier BAKERY = id("village/job_baker");
    private static final Identifier BAKERY_STEP3 = id("village/job_baker_step3");
    private static final Identifier COTTAGE = id("village/house_cottage");
    private static final Identifier LONG_HOUSE = id("village/valeholm/house_cottage");
    /** A population below the number of the builders gives no builder: this one is enough. */
    private static final int POPULATION = 6;
    private static final int SKILL = 80;
    private static final Vec3i BUILDING_SPACE = new Vec3i(20, 30, 20);
    private static final int MIN_PAIRS = 80;
    private static final int FARM_TICKS = 9000;
    private static final Identifier FARM = id("village/job_farmer");

    private VillageRebuildGameTests() {
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, path);
    }

    /** A village with one old building. */
    private record Village(VillageHeartBlockEntity heart, Settlement settlement, BlockPos origin, BoundingBox box) {
    }

    /** A bakery of the first set becomes a bakery of the catalogue, and its post keeps its skill. */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "village_rebuild_bakery")
    public static void bakeryGetsABakeryOfTheCatalogue(GameTestHelper helper) {
        rebuilds(helper, "village/homes", BAKERY, Rotation.NONE);
    }

    /** A cottage of the first set with a turn becomes a home of the catalogue. */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "village_rebuild_cottage")
    public static void cottageGetsAHomeOfTheCatalogue(GameTestHelper helper) {
        rebuilds(helper, "village/homes", COTTAGE, Rotation.CLOCKWISE_90);
    }

    /** A long house of Valeholm becomes a home of its style. */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "village_rebuild_valeholm")
    public static void longHouseGetsAHomeOfItsStyle(GameTestHelper helper) {
        rebuilds(helper, "village/valeholm/homes", LONG_HOUSE, Rotation.NONE);
    }

    private static void rebuilds(GameTestHelper helper, String homes, Identifier old, Rotation rotation) {
        ServerLevel level = helper.getLevel();
        Village village = village(helper, id(homes), old, rotation);
        VillageHeartBlockEntity heart = village.heart();
        Settlement settlement = village.settlement();
        BoundingBox area = village.box().inflatedBy(1);
        try {
            BuildingMeta before = BuildingCatalogue.buildingOfTemplate(old).orElseThrow();
            List<JobPosts.Post> posts = settlement.jobPosts().orElseThrow();
            posts.forEach(post -> settlement.jobSkills().add(post, SKILL));
            Optional<BuilderSite> site = check(level, heart, PlanVersion.FIRST);

            helper.assertTrue(site.isPresent(), "The village must replace " + old);
            Identifier next = site.get().template();
            BuildingMeta after = BuildingCatalogue.buildingOfTemplate(next).orElseThrow();
            helper.assertTrue(next.getPath().startsWith("catalogue/") && after.job().equals(before.job())
                    && after.tier() == before.tier() && after.beds() >= before.beds(),
                    "The new building must be of the catalogue, with the same use: " + next);
            helper.assertTrue(site.get().origin().equals(village.origin()) && site.get().rotation() == rotation,
                    "The new building must be on the same plot");
            helper.assertTrue(VillageRebuild.check(level, heart).isEmpty(), "One site at a time");

            new ConstructionRun(level, site.get().plan(level).orElseThrow(), 1).finish();
            BuilderSites.stop(level);
            heart.requestScan();
            heart.ensureGarrison(level.getGameTime());
            VillageReference reference = heart.repairReference(level).orElseThrow();
            helper.assertTrue(reference.pieces().equals(List.of(new VillageReference.Piece(next, village.origin(),
                    rotation))), "The repairs must know the new building: " + reference.pieces());
            VillageRepairData.get(level).forget(heart.getBlockPos());
            Map<BlockPos, BlockState> expected = VillageRepairs.expectedBlocks(level, reference);
            Set<BlockPos> damaged = VillageRepairs.damaged(level, heart, reference);
            helper.assertTrue(damaged.stream().filter(area::isInside).allMatch(pos -> expected.get(pos).getBlock()
                    instanceof CropBlock), "The new building must be complete: " + damaged);
            List<JobPosts.Post> renewed = settlement.jobPosts().orElseThrow();
            helper.assertTrue(renewed.size() == posts.size() && renewed.stream()
                    .allMatch(post -> settlement.jobSkills().experience(post) == SKILL),
                    "The posts must keep their skill: " + posts + " -> " + renewed);
            helper.assertTrue(check(level, heart, PlanVersion.FIRST).isEmpty(), "The next rebuild waits for the delay");
            heart.setLastRebuildTick(-1);
            helper.assertTrue(check(level, heart, PlanVersion.FIRST).isEmpty(),
                    "A building of the catalogue must stay");
        } finally {
            end(helper, village);
        }
        helper.succeed();
    }

    /** A new building that is lower than the old one: the site also removes the top of the old building. */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "village_rebuild_lower")
    public static void siteRemovesTheTopOfAHigherBuilding(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Village village = village(helper, id("village/homes"), BAKERY_STEP3, Rotation.NONE);
        try {
            StructureTemplate low = level.getStructureManager().get(BAKERY).orElseThrow();
            BoundingBox lowBox = GhostPlacement.box(low.getSize(), Rotation.NONE, Mirror.NONE, village.origin());
            int layers = village.box().maxY() - lowBox.maxY();
            BuilderSite site = BuilderSites.startReplacement(level, BAKERY, village.origin(), Rotation.NONE,
                    village.heart().getBlockPos(), layers);
            // The first tick of the site finds its box. The saved data keeps the layers.
            helper.startSequence().thenIdle(2).thenExecute(() -> {
                try {
                    BuilderSite loaded = BuilderSite.load(site.save()).orElseThrow();
                    helper.assertTrue(loaded.save().equals(site.save()), "The saved data must keep the site");
                    new ConstructionRun(level, site.plan(level).orElseThrow(), 1).finish();
                    List<BlockPos> left = BlockPos.betweenClosedStream(lowBox.minX(), lowBox.maxY() + 1, lowBox.minZ(),
                            lowBox.maxX(), village.box().maxY(), lowBox.maxZ()).map(BlockPos::immutable)
                            .filter(pos -> !level.getBlockState(pos).isAir()).toList();
                    helper.assertTrue(layers > 0 && left.isEmpty(), "Blocks above the new building: " + left);
                } finally {
                    end(helper, village);
                }
            }).thenSucceed();
        } catch (RuntimeException e) {
            end(helper, village);
            throw e;
        }
    }

    /** The setting is off by default, and it changes nothing in a new world or during an earlier delay. */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "village_rebuild_off")
    public static void villageKeepsItsBuildingsWithNoSetting(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Village village = village(helper, id("village/homes"), COTTAGE, Rotation.NONE);
        VillageHeartBlockEntity heart = village.heart();
        try {
            helper.assertFalse(WorldConfig.CONSTRUCTION_REBUILD.getDefault(), "The setting must be off by default");
            helper.assertTrue(check(level, heart, PlanVersion.LATEST).isEmpty(), "A new world keeps its buildings");
            long delay = WorldConfig.CONSTRUCTION_REBUILD_DELAY_DAYS.get() * (long) SharedConstants.TICKS_PER_GAME_DAY;
            heart.setLastRebuildTick(Math.max(0, level.getGameTime() - delay + 100));
            helper.assertTrue(check(level, heart, PlanVersion.FIRST).isEmpty(), "The delay must stop the rebuild");
            heart.setLastRebuildTick(-1);
            TestSupport.setConfigForTest(helper, WorldConfig.CONSTRUCTION_REBUILD, false);
            helper.assertTrue(check(level, heart, PlanVersion.FIRST).isEmpty(), "The setting must stop the rebuild");
            TestSupport.setConfigForTest(helper, WorldConfig.CONSTRUCTION_REBUILD, true);
            helper.assertTrue(check(level, heart, PlanVersion.FIRST).isPresent(), "The setting must start the rebuild");
        } finally {
            end(helper, village);
        }
        helper.succeed();
    }

    /**
     * A building with a thing of a player stays: a block in it or on its wall, an item in a barrel, an armor stand, a
     * tamed or named animal. It also stays with a block that only the repairs know.
     */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "village_rebuild_player")
    public static void buildingWithAThingOfAPlayerStays(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Village village = village(helper, id("village/homes"), COTTAGE, Rotation.NONE);
        VillageHeartBlockEntity heart = village.heart();
        BlockPos inside = village.origin().offset(4, 3, 4);
        VillageRepairData data = VillageRepairData.get(level);
        try {
            data.addPlayerBlock(heart.getBlockPos(), inside);
            helper.assertTrue(check(level, heart, PlanVersion.FIRST).isEmpty(), "A block of a player must stay");
            data.removePlayerBlock(heart.getBlockPos(), inside);

            BlockPos besideWall = village.origin().offset(-1, 3, 4);
            data.addPlayerBlock(heart.getBlockPos(), besideWall);
            helper.assertTrue(check(level, heart, PlanVersion.FIRST).isEmpty(),
                    "A building with a block of a player on its wall must stay");
            data.removePlayerBlock(heart.getBlockPos(), besideWall);

            level.setBlock(inside, Blocks.BIRCH_PLANKS.defaultBlockState(), Block.UPDATE_CLIENTS);
            data.addOldBlocks(heart.getBlockPos(), Set.of(inside));
            helper.assertTrue(check(level, heart, PlanVersion.FIRST).isEmpty(),
                    "A block that is not in the template and that the repairs keep must stay");
            data.removeOldBlocks(heart.getBlockPos(), Set.of(inside));

            BoundingBox box = new BoundingBox(inside);
            helper.assertTrue(VillageRebuild.isRespawnPoint(level, box, respawn(level, inside))
                    && !VillageRebuild.isRespawnPoint(level, box, respawn(level, inside.above()))
                    && !VillageRebuild.isRespawnPoint(level, box, null), "The respawn point must be in the box");

            level.setBlock(inside, Blocks.BARREL.defaultBlockState(), Block.UPDATE_CLIENTS);
            BarrelBlockEntity barrel = (BarrelBlockEntity) level.getBlockEntity(inside);
            barrel.setItem(0, new ItemStack(Items.DIAMOND));
            helper.assertTrue(check(level, heart, PlanVersion.FIRST).isEmpty(), "The items of a barrel must stay");
            barrel.clearContent();
            level.setBlock(inside, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);

            for (EntityType<?> type : List.of(EntityType.ARMOR_STAND, EntityType.MINECART)) {
                Entity entity = spawn(level, type, inside);
                boolean stays = check(level, heart, PlanVersion.FIRST).isEmpty();
                entity.discard();
                helper.assertTrue(stays, "The building must stay with " + type);
            }
            Entity cow = spawn(level, EntityType.COW, inside);
            cow.setCustomName(Component.literal("Daisy"));
            Wolf wolf = spawn(level, EntityType.WOLF, inside);
            wolf.setTame(true, false);
            Horse horse = spawn(level, EntityType.HORSE, inside);
            horse.setTamed(true);
            for (Entity animal : List.of(cow, wolf, horse)) {
                helper.assertTrue(check(level, heart, PlanVersion.FIRST).isEmpty(),
                        "The building must stay with the animal of a player: " + animal);
                animal.discard();
            }
            Entity pig = spawn(level, EntityType.PIG, inside);
            boolean goes = check(level, heart, PlanVersion.FIRST).isPresent();
            pig.discard();
            helper.assertTrue(goes, "A building with a wild animal only must go");
        } finally {
            end(helper, village);
        }
        helper.succeed();
    }

    /**
     * Almost each home and house-workshop of the first set has a building of the catalogue for its plot, in the 3 land
     * styles. The buildings with no choice stay as they are.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "village_rebuild_choices")
    public static void oldBuildingsHaveANewBuilding(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Settlement settlement = new Settlement("rebuild-choices", 0, 0, "test", "Test", 0, 0);
        Map<String, Integer> with = new HashMap<>();
        Map<String, List<String>> without = new HashMap<>();
        for (BuildingMeta meta : BuildingCatalogue.all().values()) {
            boolean old = meta.id().getNamespace().equals(FolkholdWorld.MOD_ID)
                    && meta.id().getPath().startsWith("village/") && meta.tier() == 1 && meta.beds() > 0;
            for (String style : List.of("base", "valeholm", "sunreach")) {
                if (!old || !meta.hasStyle(style)) {
                    continue;
                }
                String homes = style.equals("base") ? "village/homes" : "village/" + style + "/homes";
                VillageReference reference = new VillageReference(List.of(new VillageReference.Piece(meta.structure(),
                        BlockPos.ZERO, Rotation.NONE))).withHomes(id(homes));
                if (VillageRebuild.candidates(level, BlockPos.ZERO, settlement, reference).isEmpty()) {
                    without.computeIfAbsent(style, key -> new ArrayList<>()).add(meta.id().getPath());
                } else {
                    with.merge(style, 1, Integer::sum);
                }
            }
        }
        FolkholdWorld.LOGGER.info("Rebuild choices: {}, no choice: {}", with, without);
        with.forEach((style, count) -> helper.assertTrue(count >= 30, "Too few choices in the style " + style + ": "
                + count + ", no choice: " + without.get(style)));
        helper.assertTrue(with.size() == 3, "Each land style must have choices: " + with);
        helper.succeed();
    }

    /**
     * The builders can build each building of the catalogue that takes the place of an old building: no block of the
     * old building stays, and each block of the new one is there. The crops do not count: the plan runs in one tick,
     * and the light does not change in this time (see {@link #buildersReplaceAFarm}).
     */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "village_rebuild_each")
    public static void eachNewBuildingIsComplete(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        TestSupport.buildFloor(helper, SIZE);
        BlockPos origin = helper.absolutePos(new BlockPos(6, 1, 6));
        BoundingBox arena = GhostPlacement.box(BUILDING_SPACE, Rotation.NONE, Mirror.NONE, origin);
        List<String> wrong = new ArrayList<>();
        int pairs = 0;
        for (String style : List.of("base", "valeholm", "sunreach")) {
            BuildingPools.Variant variant = new BuildingPools.Variant(style, Optional.empty());
            for (BuildingMeta old : BuildingCatalogue.all().values()) {
                if (!old.id().getPath().startsWith("village/") || old.tier() > 1 || !old.hasStyle(style)) {
                    continue;
                }
                for (BuildingRebuild.Choice<Identifier> choice : VillageRebuild.choices(old, variant,
                        Optional.empty())) {
                    long damaged = replaceNow(level, old.structure(), choice.building(), origin, arena);
                    pairs++;
                    if (damaged > 0) {
                        wrong.add(old.id() + " -> " + choice.building() + ": " + damaged);
                    }
                }
            }
        }
        clear(level, arena);
        helper.assertTrue(pairs > MIN_PAIRS && wrong.isEmpty(), pairs + " pairs, not complete: " + wrong);
        helper.succeed();
    }

    /** Puts a building in the level and replaces it in one tick. Gives the number of the damaged blocks. */
    private static long replaceNow(ServerLevel level, Identifier old, Identifier next, BlockPos origin,
            BoundingBox arena) {
        clear(level, arena);
        StructureTemplate template = level.getStructureManager().get(old).orElseThrow();
        template.placeInWorld(level, origin, origin, GhostPlacement.settings(Rotation.NONE, Mirror.NONE)
                .addProcessor(JigsawReplacementProcessor.INSTANCE).setKnownShape(true), level.getRandom(),
                Block.UPDATE_CLIENTS);
        int height = level.getStructureManager().get(next).orElseThrow().getSize().getY();
        BuilderSite site = BuilderSites.startReplacement(level, next, origin, Rotation.NONE, origin,
                template.getSize().getY() - height);
        try {
            new ConstructionRun(level, site.plan(level).orElseThrow(), 1).finish();
        } finally {
            BuilderSites.stop(level);
        }
        VillageReference reference = new VillageReference(List.of(new VillageReference.Piece(next, origin,
                Rotation.NONE)));
        return VillageRepairs.expectedBlocks(level, reference).entrySet().stream()
                .filter(entry -> !(entry.getValue().getBlock() instanceof CropBlock))
                .filter(entry -> isDamaged(level, entry)).count();
    }

    private static boolean isDamaged(ServerLevel level, Map.Entry<BlockPos, BlockState> entry) {
        return RepairRules.isDamaged(level.getBlockState(entry.getKey()), entry.getValue());
    }

    private static boolean isField(BlockState state) {
        return state.getBlock() instanceof CropBlock || state.getBlock() instanceof FarmlandBlock;
    }

    private static void clear(ServerLevel level, BoundingBox box) {
        BlockPos.betweenClosedStream(box)
                .forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
    }

    /**
     * A repair that waits for materials does not stop the rebuild: the rebuild comes before it. A building with a
     * block in this repair stays. The builders walk to the block before they miss the material: this takes 520 ticks
     * in some runs.
     */
    @GameTest(template = "arena_large", timeoutTicks = 1200, batch = "village_rebuild_repair")
    public static void rebuildComesBeforeARepairThatWaits(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        TestSupport.setDayTimeForTest(helper, TestSupport.NOON);
        Village village = village(helper, id("village/homes"), COTTAGE, Rotation.NONE);
        TestSupport.setConfigForTest(helper, WorldConfig.CONSTRUCTION_FREE_MATERIALS, false);
        TestSupport.emptyStock(village.settlement());
        BlockPos heart = village.heart().getBlockPos();
        VillageReference other = new VillageReference(List.of(new VillageReference.Piece(COTTAGE,
                helper.absolutePos(SECOND_HOUSE), Rotation.NONE)));
        BlockPos missing = VillageRepairs.expectedBlocks(level, other).entrySet().stream()
                .filter(entry -> entry.getValue().is(BlockTags.PLANKS)).map(Map.Entry::getKey)
                .min(Comparator.naturalOrder()).orElseThrow();
        BuilderSite repair = BuilderSites.startRepair(level, heart, other, Set.of(missing));
        helper.succeedWhen(() -> {
            helper.assertTrue(repair.status() == BuilderSite.Status.MATERIALS, "The repair must wait: "
                    + repair.status());
            BuilderSite rebuild = check(level, village.heart(), PlanVersion.FIRST).orElseThrow();
            helper.assertTrue(BuilderSites.of(level, heart).equals(List.of(rebuild, repair)),
                    "The rebuild must come before the repair");
            end(helper, village);
        });
    }

    /**
     * The builders of a village with an empty stock replace a farm, with its crops. A builder can trample the
     * farmland: the repairs plant these crops again. A wild pig in the yard lives. An item that a player puts in a
     * container during the work stays in the container, or on the ground when the builders remove the container.
     */
    @GameTest(template = "arena_large", timeoutTicks = FARM_TICKS, batch = "village_rebuild_farm")
    public static void buildersReplaceAFarm(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        TestSupport.setConfigForTest(helper, WorldConfig.CONSTRUCTION_BUILDER_TICKS, 1);
        Village village = village(helper, id("village/homes"), FARM, Rotation.NONE);
        TestSupport.setConfigForTest(helper, WorldConfig.CONSTRUCTION_FREE_MATERIALS, false);
        TestSupport.emptyStock(village.settlement());
        VillageHeartBlockEntity heart = village.heart();
        Entity pig = spawn(level, EntityType.PIG, village.origin().offset(4, 1, 6));
        BuilderSite site = check(level, heart, PlanVersion.FIRST).orElseThrow();
        // A new farm can have its barrel at the same position. No new farm has a barrel above the yard.
        BlockPos barrel = village.origin().offset(3, 1, 2);
        ((BarrelBlockEntity) level.getBlockEntity(barrel)).setItem(0, new ItemStack(Items.EMERALD));
        BlockPos removed = village.origin().offset(4, 4, 6);
        level.setBlock(removed, Blocks.BARREL.defaultBlockState(), Block.UPDATE_CLIENTS);
        ((BarrelBlockEntity) level.getBlockEntity(removed)).setItem(0, new ItemStack(Items.DIAMOND));
        // The work is longer than a day: the day stays at noon, else the builders stop at night.
        helper.onEachTick(() -> TestSupport.setDayTimeForTest(helper, TestSupport.NOON));
        // The heart does not start a second rebuild: the test world has the latest plan version.
        helper.succeedWhen(() -> {
            helper.assertTrue(BuilderSites.of(level, heart.getBlockPos()).isEmpty(), "The site is open: "
                    + site.phase() + " " + site.status() + " " + site.appliedSteps() + "/" + site.totalSteps());
            Map<BlockPos, BlockState> expected = VillageRepairs.expectedBlocks(level, new VillageReference(
                    List.of(new VillageReference.Piece(site.template(), site.origin(), site.rotation()))));
            Map<Boolean, Long> crops = expected.entrySet().stream()
                    .filter(entry -> entry.getValue().getBlock() instanceof CropBlock)
                    .collect(Collectors.partitioningBy(entry -> isDamaged(level, entry), Collectors.counting()));
            List<BlockPos> damaged = expected.entrySet().stream()
                    .filter(entry -> !isField(entry.getValue()) && isDamaged(level, entry))
                    .map(entry -> entry.getKey().subtract(site.origin())).toList();
            helper.assertTrue(damaged.isEmpty(), "Not complete: " + damaged);
            helper.assertTrue(crops.get(false) > crops.get(true), "Most of the crops must grow: " + crops);
            helper.assertTrue(pig.isAlive(), "The pig must live");
            List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class,
                    AABB.of(village.box().inflatedBy(4)), item -> item.getAge() < 0);
            helper.assertTrue(items.stream().anyMatch(item -> item.getItem().is(Items.DIAMOND)),
                    "The diamond must stay on the ground with no time limit: " + items);
            helper.assertTrue(items.stream().anyMatch(item -> item.getItem().is(Items.EMERALD))
                    || (level.getBlockEntity(barrel) instanceof BarrelBlockEntity container
                            && container.countItem(Items.EMERALD) == 1),
                    "The emerald must stay in its barrel or on the ground: " + items);
            items.forEach(Entity::discard);
            pig.discard();
            end(helper, village);
        });
    }

    /** Checks the rebuild in a world of a plan version. */
    private static Optional<BuilderSite> check(ServerLevel level, VillageHeartBlockEntity heart, int version) {
        int current = VillagePlanVersion.current();
        try {
            VillagePlanVersion.set(version);
            return VillageRebuild.check(level, heart);
        } finally {
            VillagePlanVersion.set(current);
        }
    }

    private static Village village(GameTestHelper helper, Identifier homes, Identifier old, Rotation rotation) {
        ServerLevel level = helper.getLevel();
        TestSupport.setConfigForTest(helper, WorldConfig.CONSTRUCTION_REBUILD, true);
        TestSupport.setConfigForTest(helper, WorldConfig.CONSTRUCTION_FREE_MATERIALS, true);
        TestSupport.buildFloor(helper, SIZE);
        StructureTemplate template = level.getStructureManager().get(old).orElseThrow();
        StructurePlaceSettings settings = GhostPlacement.settings(rotation, Mirror.NONE)
                .addProcessor(JigsawReplacementProcessor.INSTANCE).setKnownShape(true);
        BlockPos corner = helper.absolutePos(HOUSE);
        BoundingBox moved = GhostPlacement.box(template.getSize(), rotation, Mirror.NONE, corner);
        // The turn moves the box: the origin puts the lowest corner of the box at the place of the house.
        BlockPos origin = corner.offset(corner.getX() - moved.minX(), 0, corner.getZ() - moved.minZ());
        template.placeInWorld(level, origin, origin, settings, level.getRandom(), Block.UPDATE_CLIENTS);
        BoundingBox box = GhostPlacement.box(template.getSize(), rotation, Mirror.NONE, origin);
        helper.setBlock(HEART, ModBlocks.VILLAGE_HEART.get());
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) level.getBlockEntity(helper.absolutePos(HEART));
        heart.ensureSettlement();
        heart.setRepairReference(new VillageReference(List.of(new VillageReference.Piece(old, origin, rotation)),
                List.of(), Optional.empty(), List.of(), Optional.of(homes)));
        Settlement settlement = Settlements.of(level.getServer(), heart).orElseThrow();
        settlement.setProgress(3, 0);
        settlement.setBiome("minecraft:plains");
        settlement.economy().setPopulation(POPULATION);
        settlement.setLegacyJobs(false);
        for (int i = 0; i < 4; i++) {
            TestSupport.placeBed(helper, STAFF_BEDS.east(i), Direction.SOUTH);
        }
        heart.requestScan();
        heart.ensureGarrison(level.getGameTime() + WorldConfig.GARRISON_REFILL_DELAY_SECONDS.get() * 20L);
        return new Village(heart, settlement, origin, box);
    }

    private static void end(GameTestHelper helper, Village village) {
        ServerLevel level = helper.getLevel();
        BuilderSites.stop(level);
        VillageHeartBlockEntity heart = village.heart();
        heart.getUnits().forEach(Entity::discard);
        heart.getCats().forEach(Entity::discard);
        VillageFolk.inhabitants(level, heart.getBlockPos()).forEach(Entity::discard);
        VillageRepairData.get(level).forget(heart.getBlockPos());
        helper.setBlock(HEART, Blocks.AIR);
        BlockPos.betweenClosedStream(village.box().inflatedBy(2)).filter(pos -> pos.getY() >= village.box().minY())
                .forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
    }

    private static <T extends Entity> T spawn(ServerLevel level, EntityType<T> type, BlockPos pos) {
        T entity = type.create(level, EntitySpawnReason.COMMAND);
        entity.snapTo(pos, 0, 0);
        level.addFreshEntity(entity);
        return entity;
    }

    private static ServerPlayer.RespawnConfig respawn(ServerLevel level, BlockPos pos) {
        return new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(level.dimension(), pos, 0, 0), false);
    }
}
