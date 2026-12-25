package io.github.nicolasgoyon.folkhold.world.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/** The key of the journal of the player (see {@link JournalScreen}). */
public final class JournalKeys {
    /** The category of the keys of the mod in the controls screen. */
    static final KeyMapping.Category CATEGORY =
            new KeyMapping.Category(Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "main"));

    /** Opens the journal. */
    public static final KeyMapping OPEN = new KeyMapping("key.folkhold_world.journal", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, CATEGORY);

    private JournalKeys() {
    }

    /** Registers the category of the keys of the mod and the key of the journal. */
    public static void register(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        event.register(OPEN);
    }
}
