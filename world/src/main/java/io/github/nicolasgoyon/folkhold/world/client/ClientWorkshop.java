package io.github.nicolasgoyon.folkhold.world.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiDraw;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiRect;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiText;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiTheme;
import io.github.nicolasgoyon.folkhold.world.network.WorkshopActionPayload;
import io.github.nicolasgoyon.folkhold.world.network.WorkshopEntry;
import io.github.nicolasgoyon.folkhold.world.network.WorkshopListPayload;
import io.github.nicolasgoyon.folkhold.world.workshop.PlotStatus.Warning;
import io.github.nicolasgoyon.folkhold.world.workshop.Workshop;
import io.github.nicolasgoyon.folkhold.world.workshop.WorkshopGrid;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/**
 * The building workshop on the client: the plots that the server sent, the key of the screen, and what the player sees
 * around the plot where they are.
 *
 * <ul>
 *   <li>The key opens the screen {@link WorkshopScreen}, in a workshop world only.</li>
 *   <li>A blue box shows the area of the plot. A gold box shows the box of the building: the export has the blocks of
 *       this box. A green box shows the entrance.</li>
 *   <li>A panel at the top right gives the name, the type, the size and the warnings of the plot.</li>
 * </ul>
 */
public final class ClientWorkshop {
    private static final String KEY = "folkhold_world.workshop.";
    private static final int PAD = 4;
    private static final int HUD_WIDTH = 190;
    /** The height of the box of the area of a plot. */
    private static final int AREA_HEIGHT = 1;

    /** Opens the screen of the workshop. */
    public static final KeyMapping OPEN = new KeyMapping("key.folkhold_world.workshop", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_U, JournalKeys.CATEGORY);

    private static final Map<Integer, WorkshopEntry> ENTRIES = new TreeMap<>();
    private static List<String> schematics = List.of();
    private static List<String> jobs = List.of();
    private static String author = "";

    private ClientWorkshop() {
    }

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(OPEN);
    }

    /** Receives all the plots. Called by the network handler. */
    public static void set(WorkshopListPayload payload) {
        ENTRIES.clear();
        payload.entries().forEach(entry -> ENTRIES.put(entry.index(), entry));
        schematics = payload.schematics();
        jobs = payload.jobs();
        author = payload.author();
        if (payload.open()) {
            WorkshopScreen.open();
        }
        WorkshopScreen.refresh();
    }

    /** Receives the new state of a plot. Called by the network handler. */
    public static void set(WorkshopEntry entry) {
        ENTRIES.put(entry.index(), entry);
        WorkshopScreen.refresh();
    }

    /** Forgets the plots. Called when the player leaves a world. */
    static void clear() {
        ENTRIES.clear();
        schematics = List.of();
        jobs = List.of();
        author = "";
    }

    static List<WorkshopEntry> entries() {
        return List.copyOf(ENTRIES.values());
    }

    static Optional<WorkshopEntry> entry(int index) {
        return Optional.ofNullable(ENTRIES.get(index));
    }

    static List<String> schematics() {
        return schematics;
    }

    static List<String> jobs() {
        return jobs;
    }

    /** The author of the buildings of the mod. */
    static String author() {
        return author;
    }

    static void send(String action, int index, CompoundTag data) {
        ClientPacketDistributor.sendToServer(new WorkshopActionPayload(action, index, data));
    }

    /** True if the player is in a workshop world. */
    static boolean isActive() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level != null && minecraft.player != null && Workshop.isWorkshop(minecraft.level);
    }

    /** The plot where the player is. */
    static Optional<WorkshopEntry> current() {
        LocalPlayer player = Minecraft.getInstance().player;
        return isActive() && player != null
                ? entry(WorkshopGrid.indexAt(player.getBlockX(), player.getBlockZ())) : Optional.empty();
    }

    public static void onClientTick(ClientTickEvent.Post event) {
        while (OPEN.consumeClick()) {
            Minecraft minecraft = Minecraft.getInstance();
            if (isActive() && minecraft.screen == null) {
                send("list", -1, new CompoundTag());
                WorkshopScreen.open();
            }
        }
    }

    public static void onRenderLevel(RenderLevelStageEvent.AfterTranslucentBlocks event) {
        Optional<WorkshopEntry> current = current();
        Minecraft minecraft = Minecraft.getInstance();
        if (current.isEmpty() || minecraft.level == null) {
            return;
        }
        BlockPos corner = WorkshopGrid.corner(current.get().index(), Workshop.ground(minecraft.level));
        Vec3 camera = event.getLevelRenderState().cameraRenderState.pos;
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        VertexConsumer lines = buffers.getBuffer(RenderTypes.lines());
        LineBoxes.draw(pose, lines, new AABB(corner.getX(), corner.getY() + 1.0, corner.getZ(),
                corner.getX() + WorkshopGrid.AREA, corner.getY() + 1.0 + AREA_HEIGHT,
                corner.getZ() + WorkshopGrid.AREA), 0.45F, 0.8F, 1.0F, 1.0F);
        current.get().box().ifPresent(box -> {
            LineBoxes.draw(pose, lines, bounds(corner, box).inflate(0.02), 1.0F, 0.83F, 0.5F, 1.0F);
            current.get().door().ifPresent(x -> LineBoxes.draw(pose, lines, new AABB(corner.offset(x, 1, box.minZ()))
                    .expandTowards(0.0, 1.0, 0.0).inflate(0.03), 0.4F, 1.0F, 0.4F, 1.0F));
        });
        buffers.endBatch(RenderTypes.lines());
        pose.popPose();
    }

    private static AABB bounds(BlockPos corner, BoundingBox box) {
        return new AABB(corner.getX() + box.minX(), corner.getY() + box.minY(), corner.getZ() + box.minZ(),
                corner.getX() + box.maxX() + 1.0, corner.getY() + box.maxY() + 1.0, corner.getZ() + box.maxZ() + 1.0);
    }

    public static void renderHud(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.options.hideGui || minecraft.getDebugOverlay().showDebugScreen()) {
            return;
        }
        Optional<WorkshopEntry> current = current();
        if (current.isEmpty()) {
            return;
        }
        WorkshopEntry entry = current.get();
        List<Component> lines = new ArrayList<>();
        lines.add(WorkshopScreen.name(entry));
        lines.add(WorkshopScreen.kind(entry));
        lines.add(WorkshopScreen.size(entry));
        if (entry.changed()) {
            lines.add(Component.translatable(KEY + (entry.created() ? "state.new" : "state.changed")));
        }
        int warnings = lines.size();
        for (Warning warning : entry.warnings()) {
            lines.add(Component.literal("⚠ ").append(Component.translatable(KEY + "short."
                    + warning.serializedName())));
        }
        lines.add(Component.translatable(KEY + "hint", OPEN.getTranslatedKeyMessage()));
        Font font = minecraft.font;
        int width = Math.min(HUD_WIDTH, lines.stream().mapToInt(font::width).max().orElse(0));
        int step = UiTheme.LINE + 2;
        // Below the other panels at the top right. The left side stays free for a minimap.
        HudLayout.Layout layout = HudLayout.current(minecraft, graphics, player);
        int top = layout.quests().or(layout::territory).map(rect -> rect.bottom() + HudLayout.GAP)
                .orElse(HudLayout.MARGIN + HudLayout.effectsHeight(player));
        UiRect panel = new UiRect(graphics.guiWidth() - HudLayout.MARGIN - width - 2 * PAD, top, width + 2 * PAD,
                lines.size() * step + 2 * PAD - 2);
        UiDraw.fill(graphics, panel, UiTheme.HUD);
        for (int i = 0; i < lines.size(); i++) {
            boolean last = i == lines.size() - 1;
            int color = i == 0 ? UiTheme.GOLD : last ? UiTheme.TEXT_FAINT : i >= warnings ? UiTheme.TEXT_URGENT
                    : UiTheme.TEXT;
            UiText.draw(graphics, font, lines.get(i), panel.x() + PAD, panel.y() + PAD + i * step, width, color);
        }
    }
}
