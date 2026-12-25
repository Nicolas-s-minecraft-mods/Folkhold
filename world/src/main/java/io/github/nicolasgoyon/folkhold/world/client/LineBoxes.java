package io.github.nicolasgoyon.folkhold.world.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShapeRenderer;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;

/** Draws the edges of boxes in the level, with the line width of the block outline. */
final class LineBoxes {
    private LineBoxes() {
    }

    /**
     * Draws the 12 edges of a box into a line buffer.
     *
     * @param pose     the pose, with the camera at the origin of the level coordinates
     * @param consumer the buffer of a line render type
     * @param box      the box, in level coordinates
     * @param red      the red part of the color, from 0 to 1
     * @param green    the green part of the color, from 0 to 1
     * @param blue     the blue part of the color, from 0 to 1
     * @param alpha    the opacity, from 0 to 1
     */
    static void draw(PoseStack pose, VertexConsumer consumer, AABB box, float red, float green, float blue,
            float alpha) {
        ShapeRenderer.renderShape(pose, consumer, Shapes.box(0.0, 0.0, 0.0, box.getXsize(), box.getYsize(),
                box.getZsize()), box.minX, box.minY, box.minZ, ARGB.colorFromFloat(alpha, red, green, blue),
                lineWidth());
    }

    /** The line width of the block outline for the current window. */
    static float lineWidth() {
        return Minecraft.getInstance().gameRenderer.getGameRenderState().windowRenderState.appropriateLineWidth;
    }
}
