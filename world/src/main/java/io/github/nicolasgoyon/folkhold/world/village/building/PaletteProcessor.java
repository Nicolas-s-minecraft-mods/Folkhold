package io.github.nicolasgoyon.folkhold.world.village.building;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.nicolasgoyon.folkhold.world.registry.ModStructures;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * The palette swap of a building for a biome variant: type {@code folkhold_world:palette}.
 *
 * <ul>
 *   <li>Fields: {@code palette} (the id of a rule set of {@link PaletteRules}), {@code variant} (the name of the biome
 *       variant) and {@code keep} (the positions of the template that keep their blocks).</li>
 *   <li>Each block of the rule set becomes its new block. The new block gets the properties of the old block that it
 *       has (facing, half, shape), or its default state for a swap with {@code "properties": "drop"}.</li>
 *   <li>After the swaps, each fence, wall, pane and bars block of the piece gets the shape that the game gives it from
 *       its neighbors in the piece, in the frame of the template. The walls go from the top to the bottom. A position
 *       out of the piece is air. Thus a fence that becomes a sandstone wall joins its neighbors.</li>
 *   <li>An unknown rule set, variant or block changes nothing.</li>
 * </ul>
 */
public final class PaletteProcessor extends StructureProcessor {
    public static final MapCodec<PaletteProcessor> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Identifier.CODEC.fieldOf("palette").forGetter(PaletteProcessor::palette),
            Codec.STRING.fieldOf("variant").forGetter(PaletteProcessor::variant),
            BlockPos.CODEC.listOf().optionalFieldOf("keep", List.of()).forGetter(PaletteProcessor::keep))
            .apply(instance, PaletteProcessor::new));
    private static final List<Direction> SIDES = List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH,
            Direction.WEST);

    private final Identifier palette;
    private final String variant;
    private final List<BlockPos> keep;
    private final Set<BlockPos> kept;

    public PaletteProcessor(Identifier palette, String variant, List<BlockPos> keep) {
        this.palette = palette;
        this.variant = variant;
        this.keep = List.copyOf(keep);
        this.kept = new HashSet<>(keep);
    }

    public Identifier palette() {
        return palette;
    }

    public String variant() {
        return variant;
    }

    public List<BlockPos> keep() {
        return keep;
    }

    @Override
    @Nullable
    public StructureTemplate.StructureBlockInfo process(LevelReader level, BlockPos offset, BlockPos pos,
            StructureTemplate.StructureBlockInfo raw, StructureTemplate.StructureBlockInfo info,
            StructurePlaceSettings settings, @Nullable StructureTemplate template) {
        if (kept.contains(raw.pos())) {
            return info;
        }
        BlockState swapped = swap(info.state(), PaletteRules.swaps(palette, variant).orElse(Map.of()));
        return swapped == info.state() ? info : new StructureTemplate.StructureBlockInfo(info.pos(), swapped,
                info.nbt());
    }

    @Override
    public List<StructureTemplate.StructureBlockInfo> finalizeProcessing(ServerLevelAccessor level, BlockPos offset,
            BlockPos pos, List<StructureTemplate.StructureBlockInfo> originals,
            List<StructureTemplate.StructureBlockInfo> processed, StructurePlaceSettings settings) {
        if (originals.size() != processed.size()) {
            return processed;
        }
        Map<BlockPos, BlockState> states = new HashMap<>();
        List<Integer> shaped = new ArrayList<>();
        for (int i = 0; i < originals.size(); i++) {
            states.put(originals.get(i).pos(), processed.get(i).state());
            if (isShaped(processed.get(i).state().getBlock())) {
                shaped.add(i);
            }
        }
        shaped.sort(Comparator.comparingInt((Integer i) -> -originals.get(i).pos().getY())
                .thenComparing(i -> originals.get(i).pos()));
        LevelAccessor piece = piece(states);
        List<StructureTemplate.StructureBlockInfo> result = new ArrayList<>(processed);
        for (int i : shaped) {
            BlockPos at = originals.get(i).pos();
            BlockState state = shape(states.get(at), at, states, piece);
            states.put(at, state);
            StructureTemplate.StructureBlockInfo info = processed.get(i);
            result.set(i, new StructureTemplate.StructureBlockInfo(info.pos(), state, info.nbt()));
        }
        return result;
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return ModStructures.PALETTE.get();
    }

    /**
     * The new state of a block for a set of swaps.
     *
     * @param state the state
     * @param swaps the swaps, by block id
     * @return the new state, or the same state for a block with no swap
     */
    public static BlockState swap(BlockState state, Map<String, PaletteRules.Swap> swaps) {
        PaletteRules.Swap swap = swaps.get(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        if (swap == null) {
            return state;
        }
        Optional<Block> block = BuiltInRegistries.BLOCK.getOptional(Identifier.tryParse(swap.block()));
        if (block.isEmpty()) {
            return state;
        }
        BlockState swapped = block.get().defaultBlockState();
        if (!swap.dropProperties()) {
            for (Property<?> property : state.getProperties()) {
                swapped = copy(state, property, swapped);
            }
        }
        return swapped;
    }

    /** The state of a block with the value of a property of another block, if it has this property and this value. */
    private static <T extends Comparable<T>> BlockState copy(BlockState from, Property<T> property, BlockState to) {
        Property<?> target = to.getBlock().getStateDefinition().getProperty(property.getName());
        if (target == null) {
            return to;
        }
        return set(to, target, property.getName(from.getValue(property)));
    }

    private static <T extends Comparable<T>> BlockState set(BlockState state, Property<T> property, String value) {
        return property.getValue(value).map(parsed -> state.setValue(property, parsed)).orElse(state);
    }

    private static boolean isShaped(Block block) {
        return block instanceof FenceBlock || block instanceof WallBlock || block instanceof IronBarsBlock;
    }

    /** The shape of a fence, a wall or a pane from its neighbors, as the game updates it. */
    private static BlockState shape(BlockState state, BlockPos pos, Map<BlockPos, BlockState> states,
            LevelAccessor piece) {
        BlockState shaped = state;
        for (Direction side : SIDES) {
            BlockPos next = pos.relative(side);
            shaped = shaped.updateShape(piece, piece, pos, side, next,
                    states.getOrDefault(next, Blocks.AIR.defaultBlockState()), piece.getRandom());
        }
        if (shaped.getBlock() instanceof WallBlock) {
            BlockPos above = pos.above();
            shaped = shaped.updateShape(piece, piece, pos, Direction.UP, above,
                    states.getOrDefault(above, Blocks.AIR.defaultBlockState()), piece.getRandom());
        }
        return shaped;
    }

    /**
     * A level with the blocks of a piece only: the other positions are air. The shape updates read the blocks and do
     * not change the level.
     */
    private static LevelAccessor piece(Map<BlockPos, BlockState> states) {
        InvocationHandler handler = (proxy, method, args) -> {
            String name = method.getName();
            if (name.equals("getBlockState") && args != null && args.length == 1) {
                return states.getOrDefault((BlockPos) args[0], Blocks.AIR.defaultBlockState());
            }
            if (name.equals("getFluidState") && args != null && args.length == 1) {
                return states.getOrDefault((BlockPos) args[0], Blocks.AIR.defaultBlockState()).getFluidState();
            }
            if (name.equals("getMinBuildHeight")) {
                return -2048;
            }
            if (name.equals("getHeight")) {
                return 4096;
            }
            if (method.isDefault()) {
                return InvocationHandler.invokeDefault(proxy, method, args);
            }
            return empty(method);
        };
        return (LevelAccessor) Proxy.newProxyInstance(PaletteProcessor.class.getClassLoader(),
                new Class<?>[] {LevelAccessor.class}, handler);
    }

    /** The value of a method that the shape updates do not need: no action, and an empty value. */
    @Nullable
    private static Object empty(Method method) {
        Class<?> type = method.getReturnType();
        if (type == boolean.class) {
            return false;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == long.class) {
            return 0L;
        }
        if (type == float.class) {
            return 0.0F;
        }
        if (type == double.class) {
            return 0.0D;
        }
        return null;
    }
}
