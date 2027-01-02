package io.github.nicolasgoyon.folkhold.blocks.registry;

import io.github.nicolasgoyon.folkhold.blocks.FolkholdBlocks;
import io.github.nicolasgoyon.folkhold.blocks.block.BankChestBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.BlankJobSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.BrazierBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignKind;
import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.JobSignKind;
import io.github.nicolasgoyon.folkhold.blocks.block.QuestBoardBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.VillageHeartBlock;
import io.github.nicolasgoyon.folkhold.blocks.feature.FeatureBlock;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The blocks of the library. */
public final class ModBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(FolkholdBlocks.MOD_ID);

    /** Hard to break, as obsidian: the player must want to destroy the village. */
    public static final DeferredBlock<VillageHeartBlock> VILLAGE_HEART = BLOCKS.registerBlock("village_heart",
            VillageHeartBlock::new,
            () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .strength(50.0F, 1200.0F)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.STONE)
                    .lightLevel(state -> 7));

    /** Marker of an archer post in the village structure. The archer stands on top of it. */
    public static final DeferredBlock<FeatureBlock> WATCH_POST = BLOCKS.registerBlock("watch_post",
            FeatureBlock::new, () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.0F, 3.0F)
                    .sound(SoundType.WOOD));

    /** Chest of the village bank. It resists explosions, as obsidian. */
    public static final DeferredBlock<BankChestBlock> BANK_CHEST = BLOCKS.registerBlock("bank_chest",
            BankChestBlock::new,
            () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(10.0F, 1200.0F)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.METAL));

    /** Wall of the village bank. It resists explosions, as obsidian. */
    public static final DeferredBlock<FeatureBlock> BANK_WALL = BLOCKS.registerBlock("bank_wall",
            FeatureBlock::new, () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .strength(4.0F, 1200.0F)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.STONE));

    /** The quest board of a faction village. */
    public static final DeferredBlock<QuestBoardBlock> QUEST_BOARD = BLOCKS.registerBlock("quest_board",
            QuestBoardBlock::new,
            () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(1.5F, 3.0F)
                    .sound(SoundType.WOOD)
                    .pushReaction(PushReaction.BLOCK)
                    .noOcclusion());

    /** A brazier of the village. It does not burn the entities. */
    public static final DeferredBlock<BrazierBlock> BRAZIER = BLOCKS.registerBlock("brazier", BrazierBlock::new,
            () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .strength(2.0F, 6.0F)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.STONE)
                    .lightLevel(BrazierBlock::lightLevel)
                    .noOcclusion());

    /** The building signs, one block for each kind. */
    public static final Map<BuildingSignKind, DeferredBlock<BuildingSignBlock>> BUILDING_SIGNS = buildingSigns();

    /** The job signs, one block for each kind. */
    public static final Map<JobSignKind, DeferredBlock<JobSignBlock>> JOB_SIGNS = jobSigns();

    /** The blank job sign: the sign of a job with no kind. Its block entity keeps the job id. */
    public static final DeferredBlock<BlankJobSignBlock> JOB_SIGN = BLOCKS.registerBlock("job_sign",
            BlankJobSignBlock::new, ModBlocks::signProperties);

    /**
     * The stabilizer: reinforced foundations of stone and copper. The events mod protects the blocks near it from the
     * natural events (tag {@code folkhold_events:stabilizer}). It has the strength of a copper block.
     */
    public static final DeferredBlock<Block> STABILIZER = BLOCKS.registerSimpleBlock("stabilizer",
            () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_ORANGE)
                    .strength(3.0F, 6.0F)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.COPPER));

    private ModBlocks() {
    }

    private static Map<BuildingSignKind, DeferredBlock<BuildingSignBlock>> buildingSigns() {
        Map<BuildingSignKind, DeferredBlock<BuildingSignBlock>> signs = new EnumMap<>(BuildingSignKind.class);
        for (BuildingSignKind kind : BuildingSignKind.values()) {
            signs.put(kind, BLOCKS.registerBlock(kind.blockId(), BuildingSignBlock::new, ModBlocks::signProperties));
        }
        return Collections.unmodifiableMap(signs);
    }

    private static Map<JobSignKind, DeferredBlock<JobSignBlock>> jobSigns() {
        Map<JobSignKind, DeferredBlock<JobSignBlock>> signs = new EnumMap<>(JobSignKind.class);
        for (JobSignKind kind : JobSignKind.values()) {
            signs.put(kind, BLOCKS.registerBlock(kind.blockId(), properties -> new JobSignBlock(kind, properties),
                    ModBlocks::signProperties));
        }
        return Collections.unmodifiableMap(signs);
    }

    private static BlockBehaviour.Properties signProperties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5F, 3.0F).sound(SoundType.WOOD)
                .noOcclusion();
    }

    /** The building sign of a kind. */
    public static BuildingSignBlock buildingSign(BuildingSignKind kind) {
        return BUILDING_SIGNS.get(kind).get();
    }

    /** The job sign of a kind. */
    public static JobSignBlock jobSign(JobSignKind kind) {
        return JOB_SIGNS.get(kind).get();
    }

    /**
     * The sign of a job: the job sign of its kind, or the blank job sign.
     *
     * @param job the job id: {@code baker} or {@code folkhold_world:baker}
     */
    public static Block jobSign(String job) {
        return JobSignKind.ofJob(job).<Block>map(ModBlocks::jobSign).orElseGet(JOB_SIGN);
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
    }
}
