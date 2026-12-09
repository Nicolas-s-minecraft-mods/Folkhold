package io.github.nicolasgoyon.folkhold.blocks.client;

import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlockEntity;
import io.github.nicolasgoyon.folkhold.blocks.block.SignForm;
import io.github.nicolasgoyon.folkhold.blocks.block.SignGeometry;
import io.github.nicolasgoyon.folkhold.blocks.block.SignSize;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.QuadTransformers;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix4f;

/**
 * The model of a sign with a frame: the frame model of the block state, with the quads of the emblem under the arm.
 * The quads go into the chunk mesh: the sign costs nothing at each frame.
 *
 * <p>The emblem of a building sign is the emblem of its kind. The emblem of a job sign comes from the model data of
 * its block entity ({@link JobSignBlockEntity#EMBLEM}). A job sign with no emblem model shows the
 * {@link SignEmblems#GENERIC} emblem. {@link JobSignRenderer} shows the icon item on it.
 *
 * <p>A job sign on a wall that is not large also has the end mark: a small copy of the emblem at the outer end of the
 * emblem, with its front toward the facing (see {@link SignEmblems#endMark}). A view from straight in front of the
 * workshop sees it. The building signs have no end mark.
 *
 * <p>The size of the sign ({@link BuildingSignBlock#SIZE}) scales the frame and the emblem (see
 * {@link SignGeometry#frame}). The faces of a sign larger than {@link SignSize#SMALL} have no cull face: the sign goes
 * out of its block. A large sign also has a lantern ({@link SignEmblems#LANTERN}).
 *
 * <p>The emblem has the block light {@value #EMBLEM_LIGHT} in its vertices: at night, it stays as bright as an emblem
 * near a torch. The game uses the higher value of this light and of the light of the world.
 */
public class SignEmblemModel extends BakedModelWrapper<BakedModel> {
    /** The block light of the emblem quads. */
    static final int EMBLEM_LIGHT = 11;
    @Nullable
    private final ResourceLocation fixedEmblem;
    private final Function<ResourceLocation, Optional<BakedModel>> emblems;
    private final Optional<BakedModel> lantern;
    private final Map<Key, List<BakedQuad>> placed = new ConcurrentHashMap<>();
    private final Map<BlockState, List<BakedQuad>> scaledFrames = new ConcurrentHashMap<>();

    /**
     * @param frame       the frame model of the block state
     * @param fixedEmblem the emblem of a building sign, or null for a job sign
     * @param emblems     gives the model of an emblem id
     * @param lantern     the lantern model of the large signs
     */
    public SignEmblemModel(BakedModel frame, @Nullable ResourceLocation fixedEmblem,
            Function<ResourceLocation, Optional<BakedModel>> emblems, Optional<BakedModel> lantern) {
        super(frame);
        this.fixedEmblem = fixedEmblem;
        this.emblems = emblems;
        this.lantern = lantern;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand,
            ModelData extraData, @Nullable RenderType renderType) {
        if (state == null || !state.hasProperty(BuildingSignBlock.FORM)) {
            return super.getQuads(state, side, rand, extraData, renderType);
        }
        SignSize size = state.getValue(BuildingSignBlock.SIZE);
        if (side != null) {
            return size == SignSize.SMALL ? super.getQuads(state, side, rand, extraData, renderType) : List.of();
        }
        List<BakedQuad> frame = size == SignSize.SMALL ? super.getQuads(state, null, rand, extraData, renderType)
                : scaledFrames.computeIfAbsent(state, this::scaleFrame);
        ResourceLocation emblem = fixedEmblem != null ? fixedEmblem : extraData.get(JobSignBlockEntity.EMBLEM);
        List<BakedQuad> quads = placed.computeIfAbsent(new Key(emblem == null ? SignEmblems.GENERIC : emblem,
                state.getValue(BuildingSignBlock.FORM), state.getValue(BuildingSignBlock.FACING), size), this::place);
        if (quads.isEmpty()) {
            return frame;
        }
        List<BakedQuad> all = new ArrayList<>(frame.size() + quads.size());
        all.addAll(frame);
        all.addAll(quads);
        return all;
    }

    /** The model of an emblem id: the emblem, else the generic emblem, else none. */
    Optional<BakedModel> emblem(ResourceLocation id) {
        return emblems.apply(id).or(() -> emblems.apply(SignEmblems.GENERIC));
    }

    /**
     * The quads of the frame of a sign larger than {@link SignSize#SMALL}: the quads of the frame model of one block,
     * scaled around the pivot of the form. The frame model already has the turn of the facing.
     */
    private List<BakedQuad> scaleFrame(BlockState state) {
        SignForm form = state.getValue(BuildingSignBlock.FORM);
        Direction facing = state.getValue(BuildingSignBlock.FACING);
        Matrix4f matrix = SignGeometry.frame(form, facing, state.getValue(BuildingSignBlock.SIZE))
                .mul(SignGeometry.frame(form, facing, SignSize.SMALL).invert());
        RandomSource random = RandomSource.create(0);
        List<BakedQuad> quads = new ArrayList<>(super.getQuads(state, null, random, ModelData.EMPTY, null));
        for (Direction side : Direction.values()) {
            quads.addAll(super.getQuads(state, side, random, ModelData.EMPTY, null));
        }
        return transform(quads, matrix);
    }

    private List<BakedQuad> place(Key key) {
        List<BakedQuad> result = new ArrayList<>();
        emblem(key.emblem()).ifPresent(model -> {
            float[] bounds = SignEmblems.bounds(model);
            Matrix4f matrix = SignEmblems.placement(bounds, key.form(), key.facing(), key.size());
            List<BakedQuad> quads = new ArrayList<>(transform(SignEmblems.quads(model, RandomSource.create(0)),
                    matrix));
            if (fixedEmblem == null && key.form() == SignForm.WALL && key.size() != SignSize.LARGE) {
                quads.addAll(transform(SignEmblems.quads(model, RandomSource.create(0)),
                        SignEmblems.endMark(bounds, key.facing(), key.size())));
            }
            QuadTransformers.applyingLightmap(EMBLEM_LIGHT, 0).processInPlace(quads);
            result.addAll(quads);
        });
        if (key.size() == SignSize.LARGE) {
            lantern.ifPresent(model -> result.addAll(transform(SignEmblems.quads(model, RandomSource.create(0)),
                    SignEmblems.lantern(key.form(), key.facing()))));
        }
        return List.copyOf(result);
    }

    /** The quads moved by a matrix in blocks, with their faces turned. */
    private static List<BakedQuad> transform(List<BakedQuad> quads, Matrix4f matrix) {
        List<BakedQuad> moved = QuadTransformers.applying(new com.mojang.math.Transformation(matrix)).process(quads);
        List<BakedQuad> result = new ArrayList<>(moved.size());
        for (BakedQuad quad : moved) {
            result.add(new BakedQuad(quad.getVertices(), quad.getTintIndex(), Direction.rotate(matrix,
                    quad.getDirection()), quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion()));
        }
        return result;
    }

    private record Key(ResourceLocation emblem, SignForm form, Direction facing, SignSize size) {
    }
}
