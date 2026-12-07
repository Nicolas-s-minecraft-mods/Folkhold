package io.github.nicolasgoyon.folkhold.blocks.client;

import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlockEntity;
import io.github.nicolasgoyon.folkhold.blocks.block.SignForm;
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
 */
public class SignEmblemModel extends BakedModelWrapper<BakedModel> {
    @Nullable
    private final ResourceLocation fixedEmblem;
    private final Function<ResourceLocation, Optional<BakedModel>> emblems;
    private final Map<Key, List<BakedQuad>> placed = new ConcurrentHashMap<>();

    /**
     * @param frame       the frame model of the block state
     * @param fixedEmblem the emblem of a building sign, or null for a job sign
     * @param emblems     gives the model of an emblem id
     */
    public SignEmblemModel(BakedModel frame, @Nullable ResourceLocation fixedEmblem,
            Function<ResourceLocation, Optional<BakedModel>> emblems) {
        super(frame);
        this.fixedEmblem = fixedEmblem;
        this.emblems = emblems;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand,
            ModelData extraData, @Nullable RenderType renderType) {
        List<BakedQuad> frame = super.getQuads(state, side, rand, extraData, renderType);
        if (side != null || state == null || !state.hasProperty(BuildingSignBlock.FORM)) {
            return frame;
        }
        ResourceLocation emblem = fixedEmblem != null ? fixedEmblem : extraData.get(JobSignBlockEntity.EMBLEM);
        List<BakedQuad> quads = placed.computeIfAbsent(new Key(emblem == null ? SignEmblems.GENERIC : emblem,
                state.getValue(BuildingSignBlock.FORM), state.getValue(BuildingSignBlock.FACING)), this::place);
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

    private List<BakedQuad> place(Key key) {
        Optional<BakedModel> model = emblem(key.emblem());
        if (model.isEmpty()) {
            return List.of();
        }
        List<BakedQuad> quads = SignEmblems.quads(model.get(), RandomSource.create(0));
        Matrix4f matrix = SignEmblems.placement(SignEmblems.bounds(model.get()), key.form(), key.facing());
        List<BakedQuad> moved = QuadTransformers.applying(new com.mojang.math.Transformation(matrix)).process(quads);
        List<BakedQuad> result = new ArrayList<>(moved.size());
        for (BakedQuad quad : moved) {
            result.add(new BakedQuad(quad.getVertices(), quad.getTintIndex(), Direction.rotate(matrix,
                    quad.getDirection()), quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion()));
        }
        return List.copyOf(result);
    }

    private record Key(ResourceLocation emblem, SignForm form, Direction facing) {
    }
}
