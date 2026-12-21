package io.github.nicolasgoyon.folkhold.world.client;

import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.client.ConstructionGhost.Ghost;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

/**
 * The faces of a construction ghost, ready to draw: one list of vertices for each section of {@link GhostSections}.
 *
 * <ul>
 *   <li>The vertices of a section are relative to the section. A move of the ghost changes only the offset of the
 *       draw, so the vertices stay.</li>
 *   <li>A section makes its vertices again when the blocks that the ghost shows in the section change (see
 *       {@link Ghost#sectionStamps}), at most {@link #MAX_BUILDS} sections in each frame. A turn or a mirror of the
 *       ghost needs a new mesh.</li>
 *   <li>A face between two blocks of the ghost is not in the list: the blocks of the ghost hide it.</li>
 *   <li>The faces are translucent, with full light. Each frame puts the faces of the visible sections in the
 *       translucent buffer of the level, and the buffer sorts them from the camera.</li>
 * </ul>
 */
final class GhostMesh implements AutoCloseable {
    /** The opacity of the blocks of the ghost, from 0 to 255. */
    private static final int ALPHA = 150;
    private static final float TINT_RED = 0.75F;
    private static final float TINT_GREEN = 0.9F;
    private static final int MAX_BUILDS = 4;
    private static final int SECTION_SIZE = 16;
    private static final long MODEL_SEED = 42L;
    /** The light of the faces: the same on all the sides. */
    private static final CardinalLighting NO_SHADE = new CardinalLighting(1.0F, 1.0F, 1.0F, 1.0F, 1.0F, 1.0F);
    /** The floats of a vertex: x, y, z, u, v, and the normal. */
    private static final int FLOATS = 8;

    final Ghost ghost;
    final int shape;
    private final Long2ObjectMap<BlockState> grid = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectMap<Section> sections = new Long2ObjectOpenHashMap<>();
    private final View view = new View();

    /** A section of the ghost and its vertices. */
    private static final class Section {
        final BlockPos origin;
        /** The stamp of the blocks in the vertices, or -1 before the first build. */
        int stamp = -1;
        /** The position, the texture coordinates and the normal of each vertex. */
        float[] floats = new float[0];
        /** The color of each vertex. */
        int[] colors = new int[0];
        /** The shown blocks with no block model (for example a chest), relative to the origin of the ghost. */
        List<BlockPos> outlines = List.of();

        Section(BlockPos origin) {
            this.origin = origin;
        }

        boolean isEmpty() {
            return colors.length == 0;
        }
    }

    GhostMesh(Ghost ghost) {
        this.ghost = ghost;
        this.shape = ghost.shape;
        for (int i = 0; i < ghost.relatives.size(); i++) {
            grid.put(ghost.relatives.get(i).asLong(), ghost.placedStates.get(i));
        }
    }

    /** True if this mesh shows the blocks of the ghost: same ghost, and no turn or mirror since its creation. */
    boolean isFor(Ghost current) {
        return current == ghost && current.shape == shape;
    }

    /**
     * Makes the vertices of the changed sections again, then draws the visible sections.
     *
     * @param buffers the buffers of the level
     * @param camera  the position of the camera
     * @param frustum the view frustum
     */
    void render(MultiBufferSource.BufferSource buffers, Vec3 camera, Frustum frustum) {
        int builds = 0;
        for (Long2ObjectMap.Entry<int[]> entry : ghost.sections.long2ObjectEntrySet()) {
            long key = entry.getLongKey();
            Section section = sections.computeIfAbsent(key, unused -> new Section(GhostSections.origin(key)));
            int stamp = ghost.sectionStamps.get(key);
            if (section.stamp != stamp && builds < MAX_BUILDS) {
                build(section, entry.getValue());
                section.stamp = stamp;
                builds++;
            }
        }
        RenderType type = RenderTypes.translucentMovingBlock();
        VertexConsumer consumer = null;
        BlockPos origin = ghost.origin;
        for (Section section : sections.values()) {
            if (section.isEmpty() || !frustum.isVisible(box(section))) {
                continue;
            }
            if (consumer == null) {
                consumer = buffers.getBuffer(type);
            }
            float offsetX = (float) (origin.getX() + section.origin.getX() - camera.x);
            float offsetY = (float) (origin.getY() + section.origin.getY() - camera.y);
            float offsetZ = (float) (origin.getZ() + section.origin.getZ() - camera.z);
            float[] floats = section.floats;
            int[] colors = section.colors;
            for (int vertex = 0; vertex < colors.length; vertex++) {
                int i = vertex * FLOATS;
                consumer.addVertex(floats[i] + offsetX, floats[i + 1] + offsetY, floats[i + 2] + offsetZ,
                        colors[vertex], floats[i + 3], floats[i + 4], OverlayTexture.NO_OVERLAY,
                        LightCoordsUtil.FULL_BRIGHT, floats[i + 5], floats[i + 6], floats[i + 7]);
            }
        }
        if (consumer != null) {
            buffers.endBatch(type);
        }
    }

    /** The shown blocks with no block model, relative to the origin of the ghost. */
    List<BlockPos> outlines() {
        List<BlockPos> outlines = new ArrayList<>();
        for (Section section : sections.values()) {
            outlines.addAll(section.outlines);
        }
        return outlines;
    }

    /** Puts the vertices of the faces of the shown blocks of a section in the section. */
    private void build(Section section, int[] indexes) {
        long start = System.nanoTime();
        Minecraft minecraft = Minecraft.getInstance();
        ModelBlockRenderer renderer = new ModelBlockRenderer(false, true, minecraft.getBlockColors());
        FloatArrayList floats = new FloatArrayList();
        IntArrayList colors = new IntArrayList();
        List<BlockPos> outlines = new ArrayList<>();
        for (int index : indexes) {
            if (!ghost.shown[index]) {
                continue;
            }
            BlockPos relative = ghost.relatives.get(index);
            BlockState state = ghost.placedStates.get(index);
            if (state.getRenderShape() != RenderShape.MODEL) {
                if (!state.isAir()) {
                    outlines.add(relative);
                }
                continue;
            }
            BlockStateModel model = minecraft.getModelManager().getBlockStateModelSet().get(state);
            renderer.tesselateBlock((x, y, z, quad, instance) -> addQuad(floats, colors, x, y, z, quad, instance),
                    relative.getX() - section.origin.getX(), relative.getY() - section.origin.getY(),
                    relative.getZ() - section.origin.getZ(), view, relative, state, model, MODEL_SEED);
        }
        section.outlines = List.copyOf(outlines);
        section.floats = floats.toFloatArray();
        section.colors = colors.toIntArray();
        FolkholdWorld.LOGGER.debug("Construction ghost: section {} built in {} µs", section.origin,
                (System.nanoTime() - start) / 1000L);
    }

    /** Adds the 4 vertices of a face, with the opacity and the blue tint of the ghost. */
    private static void addQuad(FloatArrayList floats, IntArrayList colors, float x, float y, float z, BakedQuad quad,
            QuadInstance instance) {
        Vector3fc normal = quad.direction().getUnitVec3f();
        for (int vertex = 0; vertex < 4; vertex++) {
            Vector3fc position = quad.position(vertex);
            long uv = quad.packedUV(vertex);
            floats.add(position.x() + x);
            floats.add(position.y() + y);
            floats.add(position.z() + z);
            floats.add(UVPair.unpackU(uv));
            floats.add(UVPair.unpackV(uv));
            floats.add(normal.x());
            floats.add(normal.y());
            floats.add(normal.z());
            int color = ARGB.multiply(instance.getColor(vertex), quad.bakedColors().color(vertex));
            colors.add(ARGB.color(ALPHA, (int) (ARGB.red(color) * TINT_RED), (int) (ARGB.green(color) * TINT_GREEN),
                    ARGB.blue(color)));
        }
    }

    private AABB box(Section section) {
        BlockPos min = ghost.origin.offset(section.origin);
        return new AABB(min.getX(), min.getY(), min.getZ(), min.getX() + SECTION_SIZE, min.getY() + SECTION_SIZE,
                min.getZ() + SECTION_SIZE);
    }

    @Override
    public void close() {
        sections.clear();
    }

    /**
     * The blocks of the ghost for the block renderer, in the coordinates relative to the origin of the ghost. The
     * other positions are air, so a face of the ghost hides only behind another block of the ghost. The faces have
     * no shade. The colors of the biomes come from the level.
     */
    private final class View implements BlockAndTintGetter {
        @Override
        public CardinalLighting cardinalLighting() {
            return NO_SHADE;
        }

        @Override
        public LevelLightEngine getLightEngine() {
            return ghost.level.getLightEngine();
        }

        @Override
        public int getBlockTint(BlockPos blockPos, ColorResolver colorResolver) {
            return ghost.level.getBlockTint(blockPos.offset(ghost.origin), colorResolver);
        }

        @Nullable
        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            BlockState state = grid.get(pos.asLong());
            return state == null ? Blocks.AIR.defaultBlockState() : state;
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public int getHeight() {
            return ghost.level.getHeight();
        }

        @Override
        public int getMinY() {
            return ghost.level.getMinY();
        }
    }
}
