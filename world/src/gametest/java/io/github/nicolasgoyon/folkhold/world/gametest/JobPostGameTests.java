package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlockEntity;
import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.economy.Job;
import io.github.nicolasgoyon.folkhold.core.sim.economy.JobPosts;
import io.github.nicolasgoyon.folkhold.core.sim.economy.JobTrade;
import io.github.nicolasgoyon.folkhold.core.sim.economy.JobTradeRules;
import io.github.nicolasgoyon.folkhold.core.sim.economy.Prices;
import io.github.nicolasgoyon.folkhold.core.sim.economy.Recipe;
import io.github.nicolasgoyon.folkhold.core.sim.economy.Stock;
import io.github.nicolasgoyon.folkhold.core.sim.reputation.ReputationTier;
import io.github.nicolasgoyon.folkhold.core.sim.schedule.DaySchedule;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Plaza;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.VillageOutline;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.economy.Economies;
import io.github.nicolasgoyon.folkhold.world.economy.EconomyData;
import io.github.nicolasgoyon.folkhold.world.economy.ItemIds;
import io.github.nicolasgoyon.folkhold.world.economy.JobTradeOffers;
import io.github.nicolasgoyon.folkhold.world.economy.Merchants;
import io.github.nicolasgoyon.folkhold.world.economy.WorkerSkills;
import io.github.nicolasgoyon.folkhold.world.network.VillageInfoPayload.Row;
import io.github.nicolasgoyon.folkhold.world.registry.ModProfessions;
import io.github.nicolasgoyon.folkhold.world.settlement.LevelTables;
import io.github.nicolasgoyon.folkhold.world.settlement.SettlementData;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.VillageFolk;
import io.github.nicolasgoyon.folkhold.world.village.VillageGround;
import io.github.nicolasgoyon.folkhold.world.village.VillageHomes;
import io.github.nicolasgoyon.folkhold.world.village.VillageLife;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.schedule.VillageSchedule;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.SplittableRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.TradeWithVillagerEvent;

/**
 * In-game tests for the job posts (see {@link JobPosts}): the heart scans the village pieces, and each home with a job
 * sign is one job post. The tests place the pieces of the base style as the pieces of a village structure.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class JobPostGameTests {
    private static final int ARENA = 32;
    private static final BlockPos HEART = new BlockPos(16, 1, 15);
    /** The origins of the pieces, side by side north of the heart. */
    private static final List<BlockPos> ORIGINS = List.of(new BlockPos(1, 1, 1), new BlockPos(11, 1, 1),
            new BlockPos(21, 1, 1));
    private static final String FARMER = "folkhold_world:farmer";
    private static final String MASON = "folkhold_world:mason";
    private static final int POPULATION = 20;
    private static final String SCREEN = "screen.folkhold_world.village_heart.";
    /** The share of the maximum population at the start of a village (see {@code Economies.initialize}). */
    private static final double START_SHARE = 0.6;

    private JobPostGameTests() {
    }

    private record Village(VillageHeartBlockEntity heart, Settlement settlement, List<BoundingBox> boxes) {
    }

    /**
     * A village with 2 house-workshops (farmer, mason) and 1 cottage has 2 job posts. After the scan, its jobs are the
     * farmer and the mason, also with more job slots in its level.
     */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "job_posts_scan", skyAccess = true)
    public static void villageWithTwoHouseWorkshopsHasTheirJobs(GameTestHelper helper) {
        Village village = village(helper, List.of("job_farmer", "job_mason", "house_cottage"), 5);
        try {
            List<JobPosts.Post> posts = village.settlement().jobPosts().orElseThrow();
            List<String> postJobs = posts.stream().map(JobPosts.Post::jobId).sorted().toList();
            helper.assertTrue(postJobs.equals(List.of(FARMER, MASON)),
                    "Expected the posts of the farmer and the mason: " + posts);
            List<String> jobs = Economies.activeJobIds(village.settlement()).stream().sorted().toList();
            helper.assertTrue(jobs.equals(List.of(FARMER, MASON)), "Expected the jobs farmer and mason: " + jobs);
        } finally {
            end(helper, village);
        }
        helper.succeed();
    }

    /**
     * A legacy village (its save has no list of posts) keeps the job slots of its level after the scan: its post takes
     * one job slot, and the other job slots stay. The same village with no mark has only the job of its post.
     */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "job_posts_legacy", skyAccess = true)
    public static void legacyVillageKeepsItsJobs(GameTestHelper helper) {
        int level = 3;
        int slots = LevelTables.get().traits(level).jobSlots();
        List<String> slotJobs = List.of("folkhold_world:baker", "folkhold_world:miner", "folkhold_world:fisher",
                "folkhold_world:baker", "folkhold_world:miner").subList(0, slots);
        Village village = village(helper, "", List.of("job_farmer", "house_cottage"), level, POPULATION, slotJobs,
                true, "minecraft:plains");
        try {
            List<String> jobs = Economies.activeJobIds(village.settlement());
            List<String> expected = new ArrayList<>(List.of(FARMER));
            expected.addAll(slotJobs.subList(0, slots - 1));
            helper.assertTrue(jobs.equals(expected), "Expected the post and " + (slots - 1) + " legacy jobs: " + jobs);
            village.settlement().setLegacyJobs(false);
            List<String> newJobs = Economies.activeJobIds(village.settlement());
            helper.assertTrue(newJobs.equals(List.of(FARMER)), "A new village must have the job of its post: "
                    + newJobs);
        } finally {
            end(helper, village);
        }
        helper.succeed();
    }

    /**
     * A new village of level 1 at its start population (2 inhabitants of the homes) has its first post active. The
     * mason and the farmer trade, and the mason comes first in the scan order: the mason post is the first post. The
     * farmer is a food job, and food jobs get no place of their own in the order.
     */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "job_posts_start", skyAccess = true)
    public static void newVillageHasItsFirstPostAtItsStartPopulation(GameTestHelper helper) {
        startStaff(helper);
        // The cottage gives the beds of the builders and the handyman.
        Village village = village(helper, "", List.of("job_mason", "job_farmer", "house_cottage"), 1,
                startPopulation(), List.of(),
                false, "minecraft:plains");
        try {
            List<String> jobs = Economies.activeJobIds(village.settlement());
            helper.assertTrue(Economies.homeInhabitants(village.settlement()) == 2,
                    "Expected 2 inhabitants of the homes: " + Economies.homeInhabitants(village.settlement()));
            helper.assertTrue(village.settlement().jobPosts().orElseThrow().get(0).jobId().equals(MASON),
                    "The mason post must be the first post: " + village.settlement().jobPosts());
            helper.assertTrue(jobs.equals(List.of(MASON)), "Expected the active mason job: " + jobs);
        } finally {
            end(helper, village);
        }
        helper.succeed();
    }

    /**
     * A maritime village of level 1 in a biome that is not a fisher biome: its fishing hut is a post with a job that
     * is not valid. The hut takes no inhabitant, and the farmer post of the village is active at the start population.
     */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "job_posts_maritime", skyAccess = true)
    public static void postThatIsNotValidLeavesItsInhabitantsToTheNextPost(GameTestHelper helper) {
        startStaff(helper);
        Village village = village(helper, "maritime/", List.of("house_fishing_hut", "job_farmer"), 1,
                startPopulation(), List.of(), false, "minecraft:plains");
        try {
            List<String> postJobs = village.settlement().jobPosts().orElseThrow().stream()
                    .map(JobPosts.Post::jobId).sorted().toList();
            helper.assertTrue(postJobs.equals(List.of(FARMER, "folkhold_world:fisher")),
                    "Expected the posts of the farmer and the fisher: " + postJobs);
            List<String> jobs = Economies.activeJobIds(village.settlement());
            helper.assertTrue(jobs.equals(List.of(FARMER)), "Expected the active farmer job only: " + jobs);
        } finally {
            end(helper, village);
        }
        helper.succeed();
    }

    /**
     * A village with a free outline next to water, in a biome that is not a fisher biome: the post of the fisher is
     * valid and active, and it keeps its job. The settlement stays a settlement next to water with no water.
     */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "job_posts_water", skyAccess = true)
    public static void fisherNextToWaterKeepsItsPost(GameTestHelper helper) {
        Village village = village(helper, List.of("job_fisher"), 1);
        BlockPos water = HEART.offset(0, 0, 8);
        try {
            VillageHeartBlockEntity heart = village.heart();
            helper.assertTrue(!village.settlement().nearWater() && Economies.activeJobIds(village.settlement()).isEmpty(),
                    "With no water, the fisher must be inactive");
            VillageReference reference = heart.repairReference(helper.getLevel()).orElseThrow();
            heart.setRepairReference(reference.withGrounds(List.of(new VillageGround(heart.getBlockPos().getX(),
                    heart.getBlockPos().getZ(), new VillageOutline(1, new BitSet(), new Plaza(0, 0, 0), List.of())))));
            helper.setBlock(water, Blocks.WATER);
            heart.recordJobPosts();
            helper.setBlock(water, Blocks.AIR);
            heart.recordJobPosts();
            heart.renewJobPosts();
            List<String> jobs = Economies.activeJobIds(village.settlement());
            helper.assertTrue(village.settlement().nearWater() && jobs.equals(List.of("folkhold_world:fisher")),
                    "The fisher must be active next to water: " + jobs);
        } finally {
            helper.setBlock(water, Blocks.AIR);
            end(helper, village);
        }
        helper.succeed();
    }

    /**
     * A village of level 5 with the house-workshop of the blacksmith (minimum level 5) loses a level: the post keeps
     * its job and its sign, and it is inactive. At level 5 again, the post is active.
     */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "job_posts_level", skyAccess = true)
    public static void levelLossKeepsTheJobOfAPost(GameTestHelper helper) {
        String blacksmith = "folkhold_world:blacksmith";
        Village village = village(helper, List.of("job_blacksmith"), 5);
        try {
            village.heart().renewJobPosts();
            helper.assertTrue(Economies.activeJobIds(village.settlement()).equals(List.of(blacksmith)),
                    "The blacksmith must be active at level 5: " + Economies.activeJobIds(village.settlement()));
            village.settlement().setProgress(4, 0);
            village.heart().renewJobPosts();
            JobPosts.Post post = village.settlement().jobPosts().orElseThrow().get(0);
            JobSignBlockEntity sign = (JobSignBlockEntity) helper.getLevel()
                    .getBlockEntity(new BlockPos(post.x(), post.y(), post.z()));
            helper.assertTrue(post.jobId().equals(blacksmith) && sign != null && sign.job().equals("blacksmith"),
                    "The post must keep the blacksmith job and sign at level 4: " + post);
            helper.assertTrue(Economies.activeJobIds(village.settlement()).isEmpty(),
                    "The blacksmith must be inactive at level 4: " + Economies.activeJobIds(village.settlement()));
            village.settlement().setProgress(5, 0);
            helper.assertTrue(Economies.activeJobIds(village.settlement()).equals(List.of(blacksmith)),
                    "The blacksmith must be active at level 5 again: " + Economies.activeJobIds(village.settlement()));
        } finally {
            end(helper, village);
        }
        helper.succeed();
    }

    /**
     * A fishing hut in a biome that is not a fisher biome: its post gets a valid job at the check of the heart, and
     * its job sign shows the new job and an icon.
     */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "job_posts_renew", skyAccess = true)
    public static void postWithAJobOfAnOtherBiomeGetsAValidJob(GameTestHelper helper) {
        Village village = village(helper, "maritime/", List.of("house_fishing_hut"), 1, POPULATION, List.of(), false,
                "minecraft:plains");
        try {
            village.heart().renewJobPosts();
            assertValidPostAndSign(helper, village, 1);
            helper.assertFalse(village.settlement().jobPosts().orElseThrow().get(0).jobId()
                    .equals("folkhold_world:fisher"), "The fisher post must get a new job");
        } finally {
            end(helper, village);
        }
        helper.succeed();
    }

    /**
     * A house-workshop with a second job sign with no job: the sign with a job is the post, and the sign with no job
     * stays empty. The item of the broken job sign keeps the job.
     */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "job_posts_two_signs", skyAccess = true)
    public static void signWithAJobComesBeforeAnEmptySignInAHome(GameTestHelper helper) {
        Village village = village(helper, List.of("job_farmer"), 3);
        try {
            BoundingBox box = village.boxes().get(0);
            BlockPos blank = BlockPos.betweenClosedStream(box).map(BlockPos::immutable)
                    .filter(pos -> pos.getY() > box.minY() && helper.getLevel().isEmptyBlock(pos)).findFirst()
                    .orElseThrow();
            helper.getLevel().setBlock(blank, ModBlocks.JOB_SIGN.get().defaultBlockState(), Block.UPDATE_CLIENTS);
            helper.assertTrue(village.heart().getLayout().scan(helper.getLevel(), village.heart().getBlockPos()),
                    "The scan area must be ready");
            village.heart().recordJobPosts();
            village.heart().renewJobPosts();
            List<JobPosts.Post> posts = village.settlement().jobPosts().orElseThrow();
            helper.assertTrue(posts.size() == 1 && posts.get(0).jobId().equals(FARMER),
                    "Expected the farmer post only: " + posts);
            JobSignBlockEntity blankSign = (JobSignBlockEntity) helper.getLevel().getBlockEntity(blank);
            helper.assertTrue(blankSign != null && blankSign.job().isEmpty(), "The second sign must stay empty");
            BlockPos signPos = new BlockPos(posts.get(0).x(), posts.get(0).y(), posts.get(0).z());
            List<ItemStack> drops = Block.getDrops(helper.getLevel().getBlockState(signPos), helper.getLevel(),
                    signPos, helper.getLevel().getBlockEntity(signPos));
            helper.assertTrue(drops.size() == 1 && Optional.ofNullable(drops.get(0)
                    .get(DataComponents.BLOCK_ENTITY_DATA)).map(data -> data.copyTagWithoutId()
                    .getStringOr(JobSignBlockEntity.JOB, "")).orElse("").equals("farmer"),
                    "The item of the job sign must keep the job: " + drops);
        } finally {
            end(helper, village);
        }
        helper.succeed();
    }

    /**
     * A house-workshop of tier 3 with 1 job sign on each storey has 3 job posts with 2 beds each. The beds of a post are
     * on the storey of its job sign. With 6 inhabitants, the 3 posts are active and each worker sleeps in its own bed.
     * With 3 inhabitants, 2 posts are active.
     */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "job_posts_storeys", skyAccess = true)
    public static void eachStoreyWithAJobSignIsAPost(GameTestHelper helper) {
        TestSupport.setConfigForTest(helper, WorldConfig.BUILDERS, 0);
        TestSupport.setConfigForTest(helper, WorldConfig.HANDYMEN, 0);
        ServerLevel level = helper.getLevel();
        Village village = village(helper, "", List.of("job_mason_step3"), 13, 6, List.of(), false,
                "minecraft:plains");
        List<Villager> villagers = new ArrayList<>();
        TestSupport.atTestEnd(helper, () -> villagers.forEach(Entity::discard));
        try {
            VillageHeartBlockEntity heart = village.heart();
            List<BlockPos> beds = heart.getLayout().beds().stream().filter(village.boxes().get(0)::isInside).toList();
            for (int y : beds.stream().map(BlockPos::getY).distinct().sorted().skip(1).toList()) {
                BlockPos pos = beds.stream().filter(bed -> bed.getY() == y).findFirst().orElseThrow().above();
                level.setBlock(pos, ModBlocks.JOB_SIGN.get().defaultBlockState(), Block.UPDATE_CLIENTS);
                ((JobSignBlockEntity) level.getBlockEntity(pos)).setJob("mason", null);
            }
            helper.assertTrue(heart.getLayout().scan(level, heart.getBlockPos()), "The scan area must be ready");
            heart.recordBeds();
            heart.recordJobPosts();
            List<JobPosts.Post> posts = village.settlement().jobPosts().orElseThrow();
            helper.assertTrue(posts.size() == 3 && posts.stream().allMatch(post -> post.jobId().equals(MASON)
                    && post.homeBeds() == 2), "Expected 3 posts of the mason with 2 beds: " + posts);
            for (JobPosts.Post post : posts) {
                List<BlockPos> ofPost = heart.homes().orElseThrow().bedsOf(post);
                helper.assertTrue(ofPost.size() == 2 && ofPost.stream().allMatch(bed -> bed.getY() <= post.y()
                        && post.y() - bed.getY() < 4), "The beds of " + post + " must be on its storey: " + ofPost);
            }
            helper.assertTrue(Economies.activeJobIds(village.settlement()).equals(List.of(MASON, MASON, MASON)),
                    "6 inhabitants must work at 3 posts: " + Economies.activeJobIds(village.settlement()));

            for (int i = 0; i < 6; i++) {
                villagers.add(VillageFolk.spawn(level, heart.getBlockPos(), VillageFolk.professionOf(MASON)));
            }
            heart.claimHomeBeds();
            List<BlockPos> homes = homes(level, villagers, VillageFolk.professionOf(MASON));
            helper.assertTrue(homes.stream().distinct().count() == 6 && homes.stream().allMatch(beds::contains),
                    "Each worker must have its own bed in the home: " + homes);

            village.settlement().economy().setPopulation(3);
            helper.assertTrue(Economies.activeJobIds(village.settlement()).equals(List.of(MASON, MASON)),
                    "3 inhabitants must work at 2 posts: " + Economies.activeJobIds(village.settlement()));
        } finally {
            villagers.forEach(Entity::discard);
            end(helper, village);
        }
        helper.succeed();
    }

    /**
     * A job sign with no job in a cottage (for example a sign that a player places) is a post: the heart chooses its
     * job and writes it on the sign. A job sign with no job out of the homes is not a post and stays empty.
     */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "job_posts_empty_sign", skyAccess = true)
    public static void emptyJobSignInAHomeGetsAJob(GameTestHelper helper) {
        Village village = village(helper, List.of("house_cottage"), 3);
        try {
            helper.assertTrue(village.settlement().jobPosts().orElseThrow().isEmpty(), "A cottage has no post");
            BoundingBox box = village.boxes().get(0);
            BlockPos inside = BlockPos.betweenClosedStream(box).map(BlockPos::immutable)
                    .filter(pos -> pos.getY() > box.minY() && helper.getLevel().isEmptyBlock(pos)).findFirst()
                    .orElseThrow();
            BlockPos outside = helper.absolutePos(new BlockPos(16, 2, 25));
            helper.getLevel().setBlock(inside, ModBlocks.JOB_SIGN.get().defaultBlockState(), Block.UPDATE_CLIENTS);
            helper.getLevel().setBlock(outside, ModBlocks.JOB_SIGN.get().defaultBlockState(), Block.UPDATE_CLIENTS);
            helper.assertTrue(village.heart().getLayout().scan(helper.getLevel(), village.heart().getBlockPos()),
                    "The scan area must be ready");
            village.heart().recordJobPosts();
            village.heart().renewJobPosts();
            assertValidPostAndSign(helper, village, 1);
            JobSignBlockEntity sign = (JobSignBlockEntity) helper.getLevel().getBlockEntity(outside);
            helper.assertTrue(sign != null && sign.job().isEmpty(), "A sign out of the homes must stay empty");
            helper.getLevel().setBlock(outside, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        } finally {
            end(helper, village);
        }
        helper.succeed();
    }

    /**
     * A village with the house-workshop of the farmer (2 beds) and 2 cottages (3 beds each), with 5 inhabitants of the
     * homes and 3 staff villagers: the 2 inhabitants of the workshop are farmers and their {@code HOME} is a bed of the
     * workshop. The 3 inhabitants with no post sleep in the first cottage, and the builders and the handyman in the
     * second cottage. An inhabitant in excess gets no bed, and a vanilla villager that holds a bed of the workshop
     * loses it.
     */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "job_posts_households", skyAccess = true)
    public static void workersOfAPostSleepInItsHome(GameTestHelper helper) {
        startStaff(helper);
        Village village = village(helper, List.of("job_farmer", "house_cottage", "house_cottage"), 3);
        List<Villager> villagers = new ArrayList<>();
        TestSupport.atTestEnd(helper, () -> villagers.forEach(Entity::discard));
        try {
            ServerLevel level = helper.getLevel();
            BlockPos heartPos = village.heart().getBlockPos();
            helper.assertTrue(Economies.homeInhabitants(village.settlement()) == 5,
                    "Expected 5 inhabitants of the homes: " + Economies.homeInhabitants(village.settlement())
                            + ", beds at " + village.heart().getLayout().beds() + ", homes " + village.boxes());
            List<VillagerProfession> professions = VillageFolk.professions(village.settlement(),
                    VillageFolk.inhabitantCount(village.settlement()));
            professions.forEach(profession -> villagers.add(VillageFolk.spawn(level, heartPos, profession)));
            Villager extra = VillageFolk.spawn(level, heartPos, ModProfessions.INHABITANT.get());
            villagers.add(extra);
            BlockPos workshopBed = village.heart().getLayout().beds().stream()
                    .filter(village.boxes().get(0)::isInside).findFirst().orElseThrow();
            Villager stranger = EntityType.VILLAGER.create(level, EntitySpawnReason.EVENT);
            stranger.snapTo(Vec3.atBottomCenterOf(heartPos.above()));
            stranger.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), workshopBed));
            level.getPoiManager().take(type -> type.is(PoiTypes.HOME), (type, pos) -> pos.equals(workshopBed),
                    workshopBed, 1);
            level.addFreshEntity(stranger);
            villagers.add(stranger);

            helper.assertTrue(village.heart().claimHomeBeds() == 8, "Expected 8 villagers with a new bed: the 5 "
                    + "inhabitants of the homes and the 3 staff villagers");
            VillagerProfession farmer = VillageFolk.professionOf(FARMER);
            List<BlockPos> farmerBeds = homes(level, villagers, farmer);
            helper.assertTrue(farmerBeds.size() == 2 && farmerBeds.stream().distinct().count() == 2
                    && farmerBeds.stream().allMatch(village.boxes().get(0)::isInside),
                    "The 2 farmers must sleep in the workshop: " + farmerBeds);
            helper.assertTrue(farmerBeds.stream().noneMatch(bed -> hasFreeTicket(level, bed)),
                    "The farmers must hold the tickets of their beds");
            helper.assertTrue(level.getPoiManager().getInRange(type -> type.is(PoiTypes.HOME), workshopBed, 1,
                    PoiManager.Occupancy.IS_OCCUPIED).filter(record -> record.getPos().equals(workshopBed)).count() == 1,
                    "The bed of the vanilla villager must have 1 used ticket");
            List<BlockPos> otherBeds = homes(level, villagers, ModProfessions.INHABITANT.get());
            helper.assertTrue(otherBeds.size() == 3 && otherBeds.stream().distinct().count() == 3
                    && otherBeds.stream().allMatch(village.boxes().get(1)::isInside),
                    "The 3 inhabitants with no post must sleep in the cottage: " + otherBeds);
            List<BlockPos> staffBeds = new ArrayList<>(homes(level, villagers, ModProfessions.BUILDER.get()));
            staffBeds.addAll(homes(level, villagers, ModProfessions.HANDYMAN.get()));
            helper.assertTrue(staffBeds.size() == 3 && staffBeds.stream().distinct().count() == 3
                    && staffBeds.stream().allMatch(village.boxes().get(2)::isInside),
                    "The builders and the handyman must sleep in the second cottage: " + staffBeds);
            long noBed = villagers.stream().filter(villager -> villager.getVillagerData().profession().value()
                    == ModProfessions.INHABITANT.get()).filter(villager -> VillageHomes.home(level, villager).isEmpty())
                    .count();
            helper.assertTrue(noBed == 1, "One inhabitant with no post is in excess and must get no bed: " + noBed);
            helper.assertTrue(VillageHomes.home(level, stranger).isEmpty(),
                    "The vanilla villager must lose the bed of the workshop");
            helper.assertTrue(village.heart().claimHomeBeds() == 0, "The villagers must keep their beds");
            helper.assertTrue(Merchants.traders(village.settlement()).equals(List.of(farmer)),
                    "Only the farmers must trade: " + Merchants.traders(village.settlement()));
            helper.assertTrue(villagers.stream().filter(villager -> villager.getVillagerData().profession().value()
                    == ModProfessions.INHABITANT.get()).noneMatch(villager -> Merchants.isTrader(level, villager)),
                    "The inhabitants with no post must not trade");

            // A farmer that is not loaded keeps its bed when an other bed of the workshop is free.
            List<Villager> farmers = villagers.stream()
                    .filter(villager -> villager.getVillagerData().profession().value() == farmer).toList();
            BlockPos kept = VillageHomes.home(level, farmers.get(0)).orElseThrow();
            BlockPos free = VillageHomes.home(level, farmers.get(1)).orElseThrow();
            farmers.forEach(Entity::discard);
            level.getPoiManager().release(free);
            Villager newcomer = VillageFolk.spawn(level, heartPos, farmer);
            villagers.add(newcomer);
            village.heart().claimHomeBeds();
            helper.assertTrue(VillageHomes.home(level, newcomer).filter(free::equals).isPresent(),
                    "The new farmer must take the free bed " + free + ", not " + kept + ": "
                            + VillageHomes.home(level, newcomer));
        } finally {
            villagers.forEach(Entity::discard);
            end(helper, village);
        }
        helper.succeed();
    }

    /**
     * With the default config, a production cycle gives no experience. With {@code skillCycleExperience} at 2, the
     * farmer post gets the experience of a production cycle. It also gets the experience of a trade of a player with a
     * farmer. The save keeps the experience. The farmers show the skill level of the post as their vanilla level:
     * Novice, then Apprentice at 10 experience. The inhabitants with no post keep the level 1.
     */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "job_posts_skill", skyAccess = true)
    public static void postGetsExperienceFromCyclesAndTrades(GameTestHelper helper) {
        startStaff(helper);
        TestSupport.setConfigForTest(helper, WorldConfig.ECONOMY_SKILL_CYCLE_EXPERIENCE, 2);
        TestSupport.setConfigForTest(helper, WorldConfig.ECONOMY_SKILL_NEED_TRADE_EXPERIENCE, 1);
        Village village = village(helper, List.of("job_farmer", "house_cottage"), 3);
        List<Villager> villagers = new ArrayList<>();
        TestSupport.atTestEnd(helper, () -> villagers.forEach(Entity::discard));
        try {
            ServerLevel level = helper.getLevel();
            MinecraftServer server = level.getServer();
            Settlement settlement = village.settlement();
            settlement.economy().setInitialized(true);
            JobPosts.Post farm = settlement.jobPosts().orElseThrow().get(0);
            helper.assertTrue(farm.jobId().equals(FARMER), "The first post must be the farmer: " + farm);
            VillageFolk.professions(settlement, VillageFolk.inhabitantCount(settlement))
                    .forEach(profession -> villagers.add(VillageFolk.spawn(level, village.heart().getBlockPos(),
                            profession)));
            village.heart().claimHomeBeds();
            village.heart().updateWorkers();
            VillagerProfession farmerProfession = VillageFolk.professionOf(FARMER);
            List<Villager> farmers = villagers.stream()
                    .filter(villager -> villager.getVillagerData().profession().value() == farmerProfession).toList();
            helper.assertTrue(farmers.size() == 2, "Expected 2 farmers: " + farmers.size());
            helper.assertTrue(farmers.stream().allMatch(farmer -> WorkerSkills.sourceOf(settlement, farmer)
                    .map(WorkerSkills.Source::post).filter(farm::equals).isPresent()),
                    "The farmers must have the skill of the farmer post");

            TestSupport.setConfigForTest(helper, WorldConfig.ECONOMY_SKILL_CYCLE_EXPERIENCE,
                    WorldConfig.ECONOMY_SKILL_CYCLE_EXPERIENCE.getDefault());
            Economies.runCycle(server, settlement, new SplittableRandom(1));
            helper.assertTrue(settlement.jobSkills().experience(farm) == 0,
                    "With the default config, a cycle must give no experience: "
                            + settlement.jobSkills().experience(farm));
            TestSupport.setConfigForTest(helper, WorldConfig.ECONOMY_SKILL_CYCLE_EXPERIENCE, 2);
            Economies.runCycle(server, settlement, new SplittableRandom(1));
            helper.assertTrue(settlement.jobSkills().experience(farm) == 2,
                    "Expected 2 experience after a cycle: " + settlement.jobSkills().experience(farm));

            Villager trader = farmers.get(0);
            settlement.economy().stock().set("minecraft:wheat", 64);
            MerchantOffer wheat = new MerchantOffer(new ItemCost(Items.EMERALD, 1), Optional.empty(),
                    new ItemStack(Items.WHEAT, 4), 16, 0, Merchants.PRICE_MULTIPLIER);
            Merchants.onTrade(new TradeWithVillagerEvent(helper.makeMockPlayer(GameType.SURVIVAL), wheat, trader));
            helper.assertTrue(settlement.jobSkills().experience(farm) == 3,
                    "Expected 3 experience after a trade: " + settlement.jobSkills().experience(farm));
            helper.assertTrue(trader.getVillagerData().level() == 1 && trader.getVillagerXp() == 3,
                    "The trader must be a Novice with 3 experience: " + trader.getVillagerData().level() + ", "
                            + trader.getVillagerXp());

            settlement.jobSkills().add(farm, 7);
            helper.assertTrue(WorkerSkills.applyAll(settlement, villagers) == 2,
                    "The 2 farmers must get the new level");
            helper.assertTrue(farmers.stream().allMatch(farmer -> farmer.getVillagerData().level() == 2
                    && farmer.getVillagerXp() == 10), "The farmers must be Apprentices with 10 experience");
            helper.assertTrue(villagers.stream().filter(villager -> !farmers.contains(villager))
                    .allMatch(villager -> villager.getVillagerData().level() == 1),
                    "The other inhabitants must keep the level 1");
            helper.assertTrue(WorkerSkills.applyAll(settlement, villagers) == 0, "A second update must change nothing");

            CompoundTag saved = SettlementData.get(server).save(new CompoundTag(), server.registryAccess());
            ListTag settlements = saved.getListOrEmpty("Settlements");
            boolean found = false;
            for (int i = 0; i < settlements.size(); i++) {
                CompoundTag entry = settlements.getCompoundOrEmpty(i);
                if (!entry.getStringOr("Id", "").equals(settlement.id())) {
                    continue;
                }
                ListTag posts = entry.getCompoundOrEmpty("JobSkills").getListOrEmpty("Posts");
                for (int j = 0; j < posts.size(); j++) {
                    CompoundTag post = posts.getCompoundOrEmpty(j);
                    found |= post.getStringOr("Job", "").equals(FARMER) && post.getIntOr("Experience", 0) == 10
                            && Arrays.equals(post.getIntArray("Sign").orElse(new int[0]), new int[] {farm.x(), farm.y(), farm.z()});
                }
            }
            helper.assertTrue(found, "The save must keep the experience of the farmer post");
        } finally {
            villagers.forEach(Entity::discard);
            end(helper, village);
        }
        helper.succeed();
    }

    /**
     * A mason shows its need trades, then the job trades of its post. The job trade with the item of a need trade does
     * not show. A job buy trade puts items in the stock and gives 2 experience to the post. Its uses do not refill
     * before the next week, also with free room in the stock.
     */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "job_posts_job_trades", skyAccess = true)
    public static void workerShowsItsJobTrades(GameTestHelper helper) {
        startStaff(helper);
        TestSupport.setConfigForTest(helper, WorldConfig.ECONOMY_SKILL_JOB_TRADE_EXPERIENCE, 2);
        TestSupport.setConfigForTest(helper, WorldConfig.ECONOMY_JOB_TRADES_ENABLED, true);
        Village village = village(helper, List.of("job_mason", "house_cottage"), 3);
        List<Villager> villagers = new ArrayList<>();
        TestSupport.atTestEnd(helper, () -> villagers.forEach(Entity::discard));
        try {
            ServerLevel level = helper.getLevel();
            MinecraftServer server = level.getServer();
            Settlement settlement = village.settlement();
            settlement.economy().setInitialized(true);
            SettlementData.get(server).addTreasury(settlement.factionId(), 10_000);
            VillageFolk.professions(settlement, VillageFolk.inhabitantCount(settlement))
                    .forEach(profession -> villagers.add(VillageFolk.spawn(level, village.heart().getBlockPos(),
                            profession)));
            village.heart().claimHomeBeds();
            village.heart().updateWorkers();
            Villager mason = villagers.stream().filter(villager -> villager.getVillagerData().profession().value()
                    == VillageFolk.professionOf(MASON)).findFirst().orElseThrow();
            WorkerSkills.Source source = WorkerSkills.sourceOf(settlement, mason).orElseThrow();
            helper.assertTrue(source.post() != null && source.jobId().equals(MASON), "The mason must have its post");

            long week = JobTradeOffers.week(level);
            List<JobTrade> selection = JobTradeOffers.selection(settlement, source, week);
            JobTrade sold = selection.stream().filter(trade -> trade.direction() == JobTrade.Direction.SELL)
                    .findFirst().orElseThrow();
            JobTrade bought = selection.stream().filter(trade -> trade.direction() == JobTrade.Direction.BUY)
                    .findFirst().orElseThrow();
            Job job = EconomyData.jobs().get(MASON);
            int population = settlement.economy().population();
            Stock stock = settlement.economy().stock();
            stock.asMap().keySet().stream().toList().forEach(item -> stock.set(item, 0));
            job.recipe().inputs().forEach(input -> stock.set(input.item(),
                    Prices.target(EconomyData.catalog().info(input.item()), population)));
            String other = job.recipe().outputs().stream().map(Recipe.Output::item)
                    .filter(item -> !item.equals(sold.item())).findFirst().orElseThrow();
            stock.set(sold.item(), 64);
            stock.set(other, 64);

            MerchantOffers offers = Merchants.workerOffers(level, settlement, ReputationTier.NEUTRAL, mason, 0);
            List<MerchantOffer> marked = offers.stream().filter(offer -> JobTradeOffers.mark(offer).isPresent())
                    .toList();
            helper.assertTrue(offers.size() > marked.size(), "The mason must show need trades: " + offers.size());
            helper.assertTrue(offers.indexOf(marked.get(0)) == offers.size() - marked.size(),
                    "The job trades must come after the need trades");
            helper.assertTrue(marked.size() == 1 && JobTradeOffers.mark(marked.get(0)).orElseThrow().trade()
                    .equals(bought), "Only the job buy trade must show: " + marked.size());
            String soldId = sold.item();
            helper.assertTrue(offers.stream().filter(offer -> ItemIds.id(offer.getResult().getItem()).equals(soldId))
                    .count() == 1, "The item of a need trade must show one time");

            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            int target = Prices.target(EconomyData.catalog().info(bought.item()), population);
            int weekly = JobTradeRules.weeklyUses(bought, 1);
            String key = JobTradeOffers.sourceKey(source);
            int trades = 0;
            for (int round = 0; round <= weekly; round++) {
                stock.set(bought.item(), target);
                Optional<MerchantOffer> offer = JobTradeOffers.offers(server, settlement, ReputationTier.NEUTRAL,
                        source, week, Set.of()).stream().filter(found -> JobTradeOffers.mark(found)
                        .filter(mark -> mark.trade().equals(bought)).isPresent()).findFirst();
                if (offer.isEmpty()) {
                    break;
                }
                for (int use = 0; use < offer.get().getMaxUses(); use++) {
                    int before = stock.count(bought.item());
                    int experience = settlement.jobSkills().experience(source.post());
                    Merchants.onTrade(new TradeWithVillagerEvent(player, offer.get(), mason));
                    helper.assertTrue(stock.count(bought.item()) == before + offer.get().getCostA().getCount(),
                            "The job trade must put the items in the stock");
                    helper.assertTrue(settlement.jobSkills().experience(source.post()) == experience + 2,
                            "A job trade must give 2 experience");
                    trades++;
                }
            }
            helper.assertTrue(trades == weekly && settlement.jobTradeUses().used(key, MASON, week, bought) == weekly,
                    "Expected " + weekly + " uses in the week: " + trades);
            stock.set(bought.item(), target);
            helper.assertTrue(JobTradeOffers.offers(server, settlement, ReputationTier.NEUTRAL, source, week,
                    Set.of()).stream().noneMatch(offer -> JobTradeOffers.mark(offer)
                    .filter(mark -> mark.trade().equals(bought)).isPresent()),
                    "The uses must not refill before the next week");
            WorkerSkills.Source later = new WorkerSkills.Source(source.post(), MASON);
            helper.assertTrue(JobTradeOffers.offers(server, settlement, ReputationTier.NEUTRAL, later, week + 1,
                    Set.of()).stream().anyMatch(offer -> JobTradeOffers.mark(offer).isPresent()),
                    "The next week must have job trades");
        } finally {
            villagers.forEach(Entity::discard);
            end(helper, village);
        }
        helper.succeed();
    }

    /**
     * In a capital (wealth tier 5), a trade of an Ally gives 3 times the experience to a Novice post, and a trade of a
     * Friend 2 times. A Neutral player gives the normal experience, and a Journeyman post gets no factor.
     */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "job_posts_training", skyAccess = true)
    public static void friendsTrainALowSkill(GameTestHelper helper) {
        startStaff(helper);
        TestSupport.setConfigForTest(helper, WorldConfig.ECONOMY_SKILL_FRIEND_STEP, 0.25);
        TestSupport.setConfigForTest(helper, WorldConfig.ECONOMY_SKILL_ALLY_STEP, 0.5);
        Village village = village(helper, List.of("job_farmer", "house_cottage"), 20);
        List<Villager> villagers = new ArrayList<>();
        TestSupport.atTestEnd(helper, () -> villagers.forEach(Entity::discard));
        try {
            ServerLevel level = helper.getLevel();
            Settlement settlement = village.settlement();
            helper.assertTrue(Economies.wealthTier(settlement) == 5, "The level 20 must be a capital");
            VillageFolk.professions(settlement, VillageFolk.inhabitantCount(settlement))
                    .forEach(profession -> villagers.add(VillageFolk.spawn(level, village.heart().getBlockPos(),
                            profession)));
            village.heart().claimHomeBeds();
            village.heart().updateWorkers();
            Villager farmer = villagers.stream().filter(villager -> villager.getVillagerData().profession().value()
                    == VillageFolk.professionOf(FARMER)).findFirst().orElseThrow();
            JobPosts.Post farm = WorkerSkills.sourceOf(settlement, farmer).orElseThrow().post();
            helper.assertTrue(farm != null, "The farmer must have its post");

            int[] gains = new int[3];
            ReputationTier[] tiers = {ReputationTier.ALLY, ReputationTier.FRIEND, ReputationTier.NEUTRAL};
            for (int i = 0; i < tiers.length; i++) {
                int before = settlement.jobSkills().experience(farm);
                WorkerSkills.addTrade(settlement, farmer, 1, tiers[i]);
                gains[i] = settlement.jobSkills().experience(farm) - before;
            }
            helper.assertTrue(gains[0] == 3 && gains[1] == 2 && gains[2] == 1,
                    "Expected the gains 3, 2 and 1 for an Ally, a Friend and a Neutral player: "
                            + Arrays.toString(gains));
            settlement.jobSkills().add(farm, 70 - settlement.jobSkills().experience(farm));
            WorkerSkills.addTrade(settlement, farmer, 1, ReputationTier.ALLY);
            helper.assertTrue(settlement.jobSkills().experience(farm) == 71,
                    "A Journeyman must get the normal gain: " + settlement.jobSkills().experience(farm));
        } finally {
            villagers.forEach(Entity::discard);
            end(helper, village);
        }
        helper.succeed();
    }

    /**
     * A legacy village: the household of its post does the job of the post, and its legacy job slots go to the
     * inhabitants of the cottages. The builders and the handyman sleep in the free beds of the cottages. With no list
     * of posts, each villager gets its own bed of the village.
     */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "job_posts_legacy_households", skyAccess = true)
    public static void legacyVillageGivesItsJobSlotsToTheOtherHomes(GameTestHelper helper) {
        startStaff(helper);
        Village village = village(helper, "", List.of("job_farmer", "house_cottage", "house_cottage"), 3, POPULATION,
                List.of("folkhold_world:baker", "folkhold_world:miner", "folkhold_world:fisher"), true,
                "minecraft:plains");
        List<Villager> villagers = new ArrayList<>();
        TestSupport.atTestEnd(helper, () -> villagers.forEach(Entity::discard));
        try {
            ServerLevel level = helper.getLevel();
            BlockPos heartPos = village.heart().getBlockPos();
            VillageFolk.professions(village.settlement(), VillageFolk.inhabitantCount(village.settlement()))
                    .forEach(profession -> villagers.add(VillageFolk.spawn(level, heartPos, profession)));
            village.heart().claimHomeBeds();
            List<BlockPos> farmerBeds = homes(level, villagers, VillageFolk.professionOf(FARMER));
            helper.assertTrue(farmerBeds.size() == 2 && farmerBeds.stream().allMatch(village.boxes().get(0)::isInside),
                    "The 2 farmers must sleep in the workshop: " + farmerBeds);
            long cottageWorkers = villagers.stream().filter(villager -> VillageHomes.home(level, villager)
                    .filter(bed -> village.boxes().get(1).isInside(bed) || village.boxes().get(2).isInside(bed))
                    .isPresent())
                    .filter(villager -> !List.of(ModProfessions.INHABITANT.get(), ModProfessions.BUILDER.get(),
                            ModProfessions.HANDYMAN.get()).contains(villager.getVillagerData().profession().value()))
                    .count();
            helper.assertTrue(cottageWorkers == 2, "Expected 2 workers of a legacy job slot in the cottages, found "
                    + cottageWorkers);
            long ownBedsWithPosts = villagers.stream().map(villager -> VillageHomes.home(level, villager))
                    .flatMap(Optional::stream).distinct().count();
            helper.assertTrue(ownBedsWithPosts == villagers.size(), "Each villager must get its own bed, also the "
                    + "builders and the handyman: " + ownBedsWithPosts + " beds for " + villagers.size()
                    + " villagers");

            villagers.forEach(Entity::discard);
            villagers.clear();
            village.settlement().setJobPosts(Optional.empty());
            List<VillageFolk.Seat> seats = VillageFolk.seats(village.settlement(),
                    VillageFolk.inhabitantCount(village.settlement()));
            helper.assertTrue(seats.stream().allMatch(seat -> seat.post() == VillageFolk.ANY_BED),
                    "A village with no list of posts gives no home of a post: " + seats);
            seats.forEach(seat -> villagers.add(VillageFolk.spawn(level, heartPos, seat.profession())));
            village.heart().claimHomeBeds();
            long ownBeds = villagers.stream().map(villager -> VillageHomes.home(level, villager))
                    .flatMap(Optional::stream).distinct().count();
            helper.assertTrue(ownBeds == villagers.size(), "In a village with no list of posts, each villager must "
                    + "get its own bed: " + ownBeds + " beds for " + villagers.size() + " villagers");
        } finally {
            villagers.forEach(Entity::discard);
            end(helper, village);
        }
        helper.succeed();
    }

    /**
     * The jobs section of the heart screen: the active jobs, one row for each post in the order of the posts (job,
     * state, workers and beds), the homes with no post, and the row for no place for a new home. The economy section
     * starts with the market rows: a village of level 3 is a hamlet.
     */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "job_posts_screen", skyAccess = true)
    public static void heartScreenShowsThePostsAndTheCottages(GameTestHelper helper) {
        startStaff(helper);
        Village village = village(helper, "", List.of("job_farmer", "job_mason", "house_cottage"), 3, 5, List.of(),
                false, "minecraft:plains");
        try {
            helper.assertTrue(Economies.homeInhabitants(village.settlement()) == 2,
                    "Expected 2 inhabitants of the homes: " + Economies.homeInhabitants(village.settlement()));
            village.heart().setHomeNoSpace(true);
            List<Row> rows = VillageLife.jobsSection(village.heart(), village.settlement()).rows();
            helper.assertTrue(key(rows.get(0).label()).equals(SCREEN + "active_jobs")
                    && rows.get(0).value().getString().equals("1"), "Expected 1 active job: " + rows.get(0));
            assertRow(helper, rows, "job.folkhold_world.farmer", SCREEN + "post.active", 2, 2);
            assertRow(helper, rows, "job.folkhold_world.mason", SCREEN + "post.empty", 0, 2);
            Row cottages = row(helper, rows, SCREEN + "cottages");
            helper.assertTrue(cottages.value().getString().equals("1"), "Expected 1 home with no post: " + cottages);
            helper.assertTrue(key(row(helper, rows, SCREEN + "new_home").value()).equals(SCREEN + "new_home.no_space"),
                    "Expected the row for no place for a new home");
            helper.assertTrue(rows.size() == 5, "Expected 5 rows: " + rows);

            village.heart().setHomeNoSpace(false);
            List<Row> after = VillageLife.jobsSection(village.heart(), village.settlement()).rows();
            helper.assertTrue(after.stream().noneMatch(row -> key(row.label()).equals(SCREEN + "new_home")),
                    "With a place for a new home, the row must not show");

            List<Row> market = VillageLife.marketRows(village.heart(), village.settlement());
            helper.assertTrue(market.size() == 3 && key(market.get(0).value()).equals(SCREEN + "market.hamlet"),
                    "A village of level 3 must be a hamlet: " + market);
            int days = VillageSchedule.daysToMarketDay(helper.getLevel(), village.settlement());
            helper.assertTrue(key(dayOf(market.get(2).value())).equals(SCREEN + (days == 0 ? "market_day.today"
                    : days == 1 ? "market_day.tomorrow" : "market_day.days")), "Wrong market day: " + market.get(2));
            String hours = key(market.get(1).value());
            boolean open = VillageSchedule.isMarketOpen(helper.getLevel(), village.settlement());
            helper.assertTrue(hours.equals(SCREEN + (open ? "market_hours.open" : "market_hours.closed")),
                    "Wrong market hours: " + hours);
        } finally {
            end(helper, village);
        }
        helper.succeed();
    }

    /**
     * The jobs section of a legacy village: the active jobs count the legacy job slots, a post with a job that is not
     * valid shows it, and a row gives the legacy job slots and their jobs.
     */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "job_posts_screen_legacy", skyAccess = true)
    public static void heartScreenShowsTheLegacyJobs(GameTestHelper helper) {
        int level = 3;
        List<String> slotJobs = List.of("folkhold_world:baker", "folkhold_world:miner", "folkhold_world:fisher");
        Village village = village(helper, "", List.of("job_farmer", "job_mason", "house_cottage"), level, POPULATION,
                slotJobs, true, "minecraft:plains");
        try {
            List<JobPosts.Post> posts = new ArrayList<>(village.settlement().jobPosts().orElseThrow());
            int mason = posts.indexOf(posts.stream().filter(post -> post.jobId().equals(MASON)).findFirst()
                    .orElseThrow());
            JobPosts.Post old = posts.get(mason);
            posts.set(mason, new JobPosts.Post("folkhold_world:blacksmith", old.x(), old.y(), old.z(),
                    old.homeBeds()));
            village.settlement().setJobPosts(Optional.of(posts));
            int legacy = Math.min(slotJobs.size(),
                    JobPosts.legacySlots(LevelTables.get().traits(level).jobSlots(), 1));
            helper.assertTrue(legacy > 0, "The test needs legacy job slots");

            List<Row> rows = VillageLife.jobsSection(village.heart(), village.settlement()).rows();
            Object[] active = args(rows.get(0).value());
            helper.assertTrue(key(rows.get(0).value()).equals(SCREEN + "active_jobs.legacy")
                    && active[0].equals(1 + legacy) && active[1].equals(legacy),
                    "Expected the active jobs with the legacy job slots: " + rows.get(0));
            assertRow(helper, rows, "job.folkhold_world.farmer", SCREEN + "post.active", 2, 2);
            Row blacksmith = row(helper, rows, "job.folkhold_world.blacksmith");
            helper.assertTrue(key(blacksmith.value()).equals(SCREEN + "post.not_valid"),
                    "The blacksmith post at level 3 must be not valid: " + blacksmith);
            Row legacyRow = row(helper, rows, SCREEN + "legacy_jobs");
            helper.assertTrue(args(legacyRow.value())[0].equals(legacy)
                    && legacyRow.value().getString().contains(VillageLife.jobName(slotJobs.get(0)).getString()),
                    "Expected the legacy job slots and their jobs: " + legacyRow.value().getString());
        } finally {
            end(helper, village);
        }
        helper.succeed();
    }

    /**
     * The market rows at fixed day times, with the default schedule (market from 11:00 to 14:00, from 08:00 to 17:00
     * on a market day, one market day in 7 days): a village of level 5 with no free plot for its market shows "no free
     * plot". Before the first scan after a load, the state is "not checked yet". The test sets the day time and puts it
     * back in the same tick.
     */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "job_posts_screen_market", skyAccess = true)
    public static void heartScreenShowsTheMarketAtFixedTimes(GameTestHelper helper) {
        Village village = village(helper, List.of("job_farmer", "job_mason", "house_cottage"), 5);
        ServerLevel level = helper.getLevel();
        long oldTime = level.getOverworldClockTime();
        try {
            DaySchedule schedule = VillageSchedule.schedule();
            helper.assertTrue(schedule.marketStart() == 5000 && schedule.marketEnd() == 8000
                    && schedule.marketDayPeriod() == 7, "The test needs the default schedule: " + schedule);
            village.heart().setMarketNoSpace(true);
            long base = 700;
            long marketDay = base;
            while (true) {
                TestSupport.setDayTimeForTest(helper, marketDay * DaySchedule.DAY_TICKS);
                if (VillageSchedule.daysToMarketDay(level, village.settlement()) == 0) {
                    break;
                }
                marketDay++;
                helper.assertTrue(marketDay < base + 7, "No market day in 7 days");
            }

            TestSupport.setDayTimeForTest(helper, marketDay * DaySchedule.DAY_TICKS + 6000);
            List<Row> noon = VillageLife.marketRows(village.heart(), village.settlement());
            helper.assertTrue(key(noon.get(0).value()).equals(SCREEN + "market.no_space"),
                    "Expected no free plot for the market: " + noon.get(0));
            // On the market day, the market is open from the start of the work to the time at home.
            assertText(helper, noon.get(1), SCREEN + "market_hours.open", "08:00", "17:00");
            assertMarketDay(helper, noon.get(2), SCREEN + "market_day.today", 0);

            TestSupport.setDayTimeForTest(helper, marketDay * DaySchedule.DAY_TICKS + 3000);
            List<Row> marketMorning = VillageLife.marketRows(village.heart(), village.settlement());
            assertText(helper, marketMorning.get(1), SCREEN + "market_hours.open", "08:00", "17:00");

            TestSupport.setDayTimeForTest(helper, marketDay * DaySchedule.DAY_TICKS + 9000);
            List<Row> marketAfternoon = VillageLife.marketRows(village.heart(), village.settlement());
            assertText(helper, marketAfternoon.get(1), SCREEN + "market_hours.open", "08:00", "17:00");

            TestSupport.setDayTimeForTest(helper, marketDay * DaySchedule.DAY_TICKS + 11500);
            List<Row> marketEvening = VillageLife.marketRows(village.heart(), village.settlement());
            assertText(helper, marketEvening.get(1), SCREEN + "market_hours.closed", "08:00", "17:00");

            TestSupport.setDayTimeForTest(helper, (marketDay + 6) * DaySchedule.DAY_TICKS + 1000);
            List<Row> morning = VillageLife.marketRows(village.heart(), village.settlement());
            assertText(helper, morning.get(1), SCREEN + "market_hours.closed", "11:00", "14:00");
            assertMarketDay(helper, morning.get(2), SCREEN + "market_day.tomorrow", 1);

            TestSupport.setDayTimeForTest(helper, (marketDay + 3) * DaySchedule.DAY_TICKS + 9000);
            List<Row> afternoon = VillageLife.marketRows(village.heart(), village.settlement());
            assertText(helper, afternoon.get(1), SCREEN + "market_hours.closed", "11:00", "14:00");
            assertMarketDay(helper, afternoon.get(2), SCREEN + "market_day.days", 4);

            village.heart().getLayout().invalidate();
            List<Row> unknown = VillageLife.marketRows(village.heart(), village.settlement());
            helper.assertTrue(key(unknown.get(0).value()).equals(SCREEN + "market.unknown"),
                    "Before the first scan, the market must be not checked yet: " + unknown.get(0));
        } finally {
            TestSupport.setDayTimeForTest(helper, oldTime);
            village.heart().setMarketNoSpace(false);
            end(helper, village);
        }
        helper.succeed();
    }

    /**
     * A blank job sign in a home is a post with no job: its row shows "No job", not an empty name.
     */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "job_posts_screen_blank", skyAccess = true)
    public static void heartScreenShowsAPostWithNoJob(GameTestHelper helper) {
        Village village = village(helper, List.of("job_farmer", "house_cottage"), 3);
        try {
            List<JobPosts.Post> posts = new ArrayList<>(village.settlement().jobPosts().orElseThrow());
            JobPosts.Post old = posts.get(0);
            posts.set(0, new JobPosts.Post("", old.x(), old.y(), old.z(), old.homeBeds()));
            village.settlement().setJobPosts(Optional.of(posts));
            List<Row> rows = VillageLife.jobsSection(village.heart(), village.settlement()).rows();
            Row blank = row(helper, rows, SCREEN + "post.no_job");
            helper.assertTrue(key(blank.value()).equals(SCREEN + "post.not_valid"),
                    "A post with no job is not valid: " + blank);
        } finally {
            end(helper, village);
        }
        helper.succeed();
    }

    /** The text of a row value has the key and the arguments. */
    private static void assertText(GameTestHelper helper, Row row, String expectedKey, Object... expectedArgs) {
        helper.assertTrue(key(row.value()).equals(expectedKey)
                && Arrays.equals(args(row.value()), expectedArgs),
                "Expected " + expectedKey + " " + Arrays.toString(expectedArgs) + ": " + row.value());
    }

    /**
     * The market day row has the text of the days and the extra offers of the default schedule (2 offers for each
     * worker).
     */
    private static void assertMarketDay(GameTestHelper helper, Row row, String expectedKey, int days) {
        int offers = VillageSchedule.schedule().marketDayOffers();
        helper.assertTrue(offers == 2 && key(row.value()).equals(SCREEN + "market_day.offers")
                && args(row.value())[1].equals(offers), "Expected 2 extra offers: " + row.value());
        Component day = dayOf(row.value());
        helper.assertTrue(key(day).equals(expectedKey) && Arrays.equals(args(day), new Object[] {days}),
                "Expected " + expectedKey + " " + days + ": " + row.value());
    }

    /** The text of the days in the value of the market day row, with no extra offers. */
    private static Component dayOf(Component value) {
        String key = key(value);
        return key.equals(SCREEN + "market_day.offers") || key.equals(SCREEN + "market_day.offer")
                ? (Component) args(value)[0] : value;
    }

    /** The row with a label key. */
    private static Row row(GameTestHelper helper, List<Row> rows, String labelKey) {
        Optional<Row> found = rows.stream().filter(row -> key(row.label()).equals(labelKey)).findFirst();
        helper.assertTrue(found.isPresent(), "No row " + labelKey + ": " + rows);
        return found.orElseThrow();
    }

    /** The row of a post has the text of its state, its workers and the beds of its home. */
    private static void assertRow(GameTestHelper helper, List<Row> rows, String job, String state, int workers,
            int beds) {
        Row row = row(helper, rows, job);
        Object[] args = args(row.value());
        helper.assertTrue(key(row.value()).equals(state) && args[0].equals(workers) && args[1].equals(beds),
                "Expected " + state + " " + workers + "/" + beds + " for " + job + ": " + row.value());
    }

    /** The translation key of a text, or an empty text. */
    private static String key(Component text) {
        return text.getContents() instanceof TranslatableContents contents ? contents.getKey() : "";
    }

    /** The arguments of a translated text. */
    private static Object[] args(Component text) {
        return text.getContents() instanceof TranslatableContents contents ? contents.getArgs() : new Object[0];
    }

    /** True if the bed has a free ticket. */
    private static boolean hasFreeTicket(ServerLevel level, BlockPos bed) {
        return level.getPoiManager().getInRange(type -> type.is(PoiTypes.HOME), bed, 1,
                PoiManager.Occupancy.HAS_SPACE).anyMatch(record -> record.getPos().equals(bed));
    }

    /** The beds of the villagers with a profession. */
    private static List<BlockPos> homes(ServerLevel level, List<Villager> villagers, VillagerProfession profession) {
        return villagers.stream().filter(villager -> villager.getVillagerData().profession().value() == profession)
                .map(villager -> VillageHomes.home(level, villager)).flatMap(Optional::stream).toList();
    }

    /** The village has the posts, each post has a valid job, and its job sign shows this job and an icon. */
    private static void assertValidPostAndSign(GameTestHelper helper, Village village, int count) {
        List<JobPosts.Post> posts = village.settlement().jobPosts().orElseThrow();
        helper.assertTrue(posts.size() == count, "Expected " + count + " posts: " + posts);
        for (JobPosts.Post post : posts) {
            helper.assertTrue(Economies.isValidJob(helper.getLevel().getServer(), village.settlement(), post.jobId()),
                    "The post must have a valid job: " + post);
            JobSignBlockEntity sign = (JobSignBlockEntity) helper.getLevel()
                    .getBlockEntity(new BlockPos(post.x(), post.y(), post.z()));
            helper.assertTrue(sign != null && JobPosts.jobId(sign.job(), FolkholdWorld.MOD_ID).equals(post.jobId())
                    && !sign.iconStack().isEmpty(), "The job sign must show the job of the post: " + post);
        }
    }

    /** The staff of the default configuration: 2 builders and 1 handyman. */
    private static void startStaff(GameTestHelper helper) {
        TestSupport.setConfigForTest(helper, WorldConfig.BUILDERS, 2);
        TestSupport.setConfigForTest(helper, WorldConfig.HANDYMEN, 1);
    }

    /** The start population of a village of level 1: 60 % of its maximum population, as in the economy. */
    private static int startPopulation() {
        return Math.max(2, (int) Math.round(LevelTables.get().traits(1).maxPopulation() * START_SHARE));
    }

    private static Village village(GameTestHelper helper, List<String> names, int level) {
        return village(helper, "", names, level, POPULATION, List.of(), false, "minecraft:plains");
    }

    /** Places the pieces, the heart and its settlement, and scans the village. */
    private static Village village(GameTestHelper helper, String style, List<String> names, int level,
            int population, List<String> slotJobs, boolean legacy, String biome) {
        TestSupport.buildFloor(helper, ARENA);
        ServerLevel serverLevel = helper.getLevel();
        StructurePlaceSettings settings = new StructurePlaceSettings()
                .addProcessor(JigsawReplacementProcessor.INSTANCE).setKnownShape(true);
        List<BoundingBox> boxes = new ArrayList<>();
        List<VillageReference.Piece> pieces = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            Identifier id = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID,
                    "village/" + style + names.get(i));
            StructureTemplate template = serverLevel.getStructureManager().get(id).orElseThrow();
            BlockPos origin = helper.absolutePos(ORIGINS.get(i));
            template.placeInWorld(serverLevel, origin, origin, settings, serverLevel.getRandom(), Block.UPDATE_CLIENTS);
            boxes.add(template.getBoundingBox(settings, origin));
            pieces.add(new VillageReference.Piece(id, origin, Rotation.NONE));
        }
        helper.setBlock(HEART, ModBlocks.VILLAGE_HEART.get());
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) helper.getLevel()
                .getBlockEntity(helper.absolutePos(HEART));
        heart.ensureSettlement();
        heart.setRepairReference(new VillageReference(pieces));
        Settlement settlement = Settlements.of(serverLevel.getServer(), heart).orElseThrow();
        settlement.setProgress(level, 0);
        settlement.setBiome(biome);
        settlement.economy().setPopulation(population);
        settlement.economy().setJobs(slotJobs);
        settlement.setLegacyJobs(legacy);
        settlement.setJobPosts(Optional.empty());
        helper.assertTrue(heart.getLayout().scan(serverLevel, heart.getBlockPos()), "The scan area must be ready");
        heart.recordBeds();
        heart.recordJobPosts();
        return new Village(heart, settlement, boxes);
    }

    /** Removes the heart and the pieces: a later test at this place must not find them. */
    private static void end(GameTestHelper helper, Village village) {
        village.settlement().setLegacyJobs(false);
        helper.setBlock(HEART, Blocks.AIR);
        village.boxes().forEach(box -> BlockPos.betweenClosedStream(box).forEach(pos -> helper.getLevel()
                .setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS)));
    }
}
