package io.github.nicolasgoyon.folkhold.world.client.renderer;

import net.minecraft.client.renderer.entity.state.IronGolemRenderState;

/** The render state of a faction golem: the state of a vanilla iron golem and the color of the armband. */
public class FactionGolemRenderState extends IronGolemRenderState {
    /** The color of the faction, in RGB. */
    public int armbandColor;
}
