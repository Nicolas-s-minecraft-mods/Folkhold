package io.github.nicolasgoyon.folkhold.world.client;

import io.github.nicolasgoyon.folkhold.core.client.ui.UiButton;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiDialog;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiDraw;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiKeyValueList;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiList;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiMenu;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiOverlay;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiRect;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiRow;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiScreen;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiText;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiTextField;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiTheme;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiTone;
import io.github.nicolasgoyon.folkhold.world.client.WorkshopFilters.State;
import io.github.nicolasgoyon.folkhold.world.client.WorkshopPickScreen.Choice;
import io.github.nicolasgoyon.folkhold.world.client.WorkshopTextScreen.Field;
import io.github.nicolasgoyon.folkhold.world.network.WorkshopEntry;
import io.github.nicolasgoyon.folkhold.world.network.WorkshopResultPayload;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingFiles;
import io.github.nicolasgoyon.folkhold.world.workshop.Definition;
import io.github.nicolasgoyon.folkhold.world.workshop.PlotStatus.Warning;
import io.github.nicolasgoyon.folkhold.world.workshop.Schematics;
import io.github.nicolasgoyon.folkhold.world.workshop.Workshop;
import io.github.nicolasgoyon.folkhold.world.workshop.WorkshopActions;
import io.github.nicolasgoyon.folkhold.world.workshop.WorkshopJobs;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/**
 * The screen of the building workshop: all the buildings, with a search, and the actions on a building (see
 * {@link WorkshopActions}).
 *
 * <ul>
 *   <li>Header: a new building, the export, and the folder of the exports in a single player world.</li>
 *   <li>Left: the search field and the filters (culture, type, job, tier, state), then the list. A gold mark shows a
 *       changed building, a green mark shows a new building, and a red mark shows a building with warnings.</li>
 *   <li>Right: the selected building: the menu of its blocks, the menu of its definition, the teleport button, and its
 *       data with its warnings.</li>
 *   <li>The status line shows the result of each action.</li>
 * </ul>
 * In the compact layout, the screen shows the list or the building, with a back button. The screen keeps the filters
 * and the selection for the next opening.
 */
public class WorkshopScreen extends UiScreen {
    private static final String KEY = "screen.folkhold_world.workshop.";
    private static final String NAMES = "folkhold_world.workshop.";
    private static final int LIST_MIN = 150;
    private static final int LIST_MAX = 190;
    private static final int CHIP = 14;
    private static final int ROW = 25;
    private static final int MARK = 3;
    private static final int HEADER_BUTTON = 14;
    private static final int DETAILS_HEADER = 24;
    private static final String MENU = " ▾";

    // State kept between two openings.
    private static String text = "";
    private static WorkshopFilters filters = WorkshopFilters.NONE;
    private static int selected = -1;

    @Nullable
    private EntryList list;
    private int listScroll;
    /** In the compact layout: true to show the building, false to show the list. */
    private boolean compactDetails;
    private UiRect detailsArea = new UiRect(0, 0, 0, 0);
    /** The space at the right of the filters, for the number of the buildings. */
    private UiRect countArea = new UiRect(0, 0, 0, 0);

    public WorkshopScreen() {
        super(Component.translatable(KEY + "title"));
    }

    @Override
    protected int preferredWidth() {
        return 580;
    }

    @Override
    protected int preferredHeight() {
        return 400;
    }

    /** Opens the screen. It selects the plot where the player is. */
    static void open() {
        if (ClientWorkshop.entry(selected).isEmpty()) {
            selected = -1;
        }
        ClientWorkshop.current().ifPresent(entry -> selected = entry.index());
        Minecraft.getInstance().setScreen(new WorkshopScreen());
    }

    // ------------------------------------------------------------------ network

    /** Shows the new state of the plots in the open screen. */
    static void refresh() {
        WorkshopScreen screen = current();
        if (screen != null && Minecraft.getInstance().screen == screen) {
            screen.rebuild();
        }
    }

    /** Shows the result of an action: in the status line of the open screen, else in the chat. */
    public static void showResult(WorkshopResultPayload payload) {
        if (payload.select() >= 0) {
            selected = payload.select();
        }
        WorkshopScreen screen = current();
        if (screen != null) {
            refresh();
            screen.showStatus(payload.message(), payload.success() ? UiTone.GOOD : UiTone.BAD);
        } else {
            Minecraft.getInstance().gui.getChat().addClientSystemMessage(payload.message());
        }
    }

    /** Forgets the state kept between two openings. Called when the player leaves a world or a server. */
    static void clear() {
        text = "";
        filters = WorkshopFilters.NONE;
        selected = -1;
    }

    /** The open screen of the workshop, also behind a menu or a dialog, or null. */
    @Nullable
    private static WorkshopScreen current() {
        return UiOverlay.rootScreen() instanceof WorkshopScreen screen ? screen : null;
    }

    private void rebuild() {
        boolean search = getFocused() instanceof UiTextField;
        boolean rows = list != null && getFocused() == list;
        rebuildWidgets();
        if (search) {
            children().stream().filter(UiTextField.class::isInstance).findFirst().ifPresent(this::setFocused);
        } else if (rows && list != null) {
            setFocused(list);
        }
    }

    private static void send(String action) {
        ClientWorkshop.send(action, selected, new CompoundTag());
    }

    // ------------------------------------------------------------------ names

    /** The name of a building: its id with no first folder. */
    static Component name(WorkshopEntry entry) {
        return Component.literal(WorkshopActions.shortName(entry.definition().id()));
    }

    /** The job or the type of a building, with its tier: "Baker · tier 2". */
    static Component kind(WorkshopEntry entry) {
        Definition definition = entry.definition();
        return Component.translatable(NAMES + "kind", definition.job().map(Workshop::jobName)
                .orElseGet(() -> Workshop.typeName(definition.type())), Component.translatable(NAMES + "tier",
                        definition.tier()));
    }

    /** The size of a building: "9 × 17, height 16". */
    static Component size(WorkshopEntry entry) {
        return entry.box().isEmpty() ? Component.translatable(NAMES + "empty")
                : Component.translatable(NAMES + "size", entry.width(), entry.depth(), entry.height());
    }

    /** The name of a village style. */
    static Component styleName(String style) {
        return Component.translatable(NAMES + "style." + style);
    }

    private static Component styleNames(Collection<String> styles) {
        List<String> all = styles.isEmpty() ? List.of(BuildingFiles.BASE) : List.copyOf(styles);
        Component names = styleName(all.get(0));
        for (String style : all.subList(1, all.size())) {
            names = names.copy().append(", ").append(styleName(style));
        }
        return names;
    }

    /** The styles of a building, and its culture when the building is for one culture of these styles only. */
    private static Component cultures(Definition definition) {
        Component names = styleNames(definition.styles());
        return definition.cultureStyle()
                .map(culture -> (Component) names.copy().append(", ").append(styleName(culture)))
                .orElse(names);
    }

    /** The texts of a building that the search reads. */
    private static String searchable(WorkshopEntry entry) {
        Definition definition = entry.definition();
        return String.join(" ", definition.id().getPath(), Workshop.typeName(definition.type()).getString(),
                definition.job().map(job -> Workshop.jobName(job).getString()).orElse(""),
                cultures(definition).getString());
    }

    // ------------------------------------------------------------------ layout

    @Override
    @Nullable
    protected Component footerHint() {
        return null;
    }

    private Optional<WorkshopEntry> selection() {
        return ClientWorkshop.entry(selected);
    }

    @Override
    protected void initBody(UiRect body) {
        if (list != null) {
            listScroll = list.scroll();
        }
        list = null;
        if (!isCompact() && selection().isEmpty()) {
            visible().stream().findFirst().ifPresent(entry -> selected = entry.index());
        }
        initHeader();
        boolean details = !isCompact() || (compactDetails && selection().isPresent());
        UiRect left = body;
        UiRect right = body;
        if (!isCompact()) {
            int listWidth = Math.max(LIST_MIN, Math.min(LIST_MAX, body.width() * 40 / 100));
            left = body.left(listWidth);
            right = body.afterLeft(listWidth, 1);
        }
        detailsArea = details ? right.inset(UiTheme.PADDING) : new UiRect(0, 0, 0, 0);
        if (!isCompact() || !details) {
            initList(left);
        }
        if (details) {
            selection().ifPresent(entry -> initDetails(detailsArea, entry));
        }
    }

    private void initHeader() {
        UiRect header = panel().top(HEADER);
        int y = header.y() + (header.height() - HEADER_BUTTON) / 2;
        int x = header.right() - UiTheme.PADDING - 14 - UiTheme.GAP;
        x -= headerButton(x, y, "export", button -> ClientWorkshop.send("export", -1, new CompoundTag()))
                .setStyle(UiButton.Style.PRIMARY).getWidth() + UiTheme.GAP;
        if (Minecraft.getInstance().hasSingleplayerServer()) {
            x -= headerButton(x, y, "folders", this::openFolders).getWidth() + UiTheme.GAP;
        }
        headerButton(x, y, "new", button -> openNew());
    }

    /** Adds a header button that ends at the x position. */
    private UiButton headerButton(int right, int y, String name, Consumer<UiButton> action) {
        Component label = Component.translatable(KEY + name);
        int w = font.width(label) + 10;
        return addRenderableWidget(UiButton.normal(new UiRect(right - w, y, w, HEADER_BUTTON), label, action));
    }

    private void openFolders(UiButton button) {
        UiMenu.open(this, rectOf(button), button.getMessage(), List.of(
                UiMenu.Action.of(Component.translatable(KEY + "folder.exports"), () -> openFolder(
                        WorkshopJobs.exports())),
                UiMenu.Action.of(Component.translatable(KEY + "folder.schematics"), () -> openFolder(
                        Schematics.folder()))));
    }

    private void openFolder(Path folder) {
        try {
            Files.createDirectories(folder);
            Util.getPlatform().openPath(folder);
        } catch (IOException e) {
            showStatus(Component.translatable(KEY + "folder.failed", folder.toString()), UiTone.BAD);
        }
    }

    private static UiRect rectOf(UiButton button) {
        return new UiRect(button.getX(), button.getY(), button.getWidth(), button.getHeight());
    }

    // ------------------------------------------------------------------ list

    private void initList(UiRect area) {
        UiRect inner = area.inset(UiTheme.PADDING);
        List<WorkshopEntry> visible = visible();
        UiRect searchRow = inner.top(UiTheme.CONTROL);
        UiTextField search = new UiTextField(searchRow, Component.translatable(KEY + "search"),
                Component.translatable(KEY + "search"));
        search.setValue(text);
        search.setResponder(value -> {
            text = value;
            if (list != null) {
                list.setItems(visible());
                selectRow();
            }
        });
        addRenderableWidget(search);

        List<Chip> chips = List.of(
                new Chip(filters.culture() == null ? all("culture") : styleName(filters.culture()),
                        filters.culture() != null, this::pickCulture),
                new Chip(filters.type() == null ? all("type") : Workshop.typeName(filters.type()),
                        filters.type() != null, this::pickType),
                new Chip(filters.job() == null ? all("job") : Workshop.jobName(filters.job()), filters.job() != null,
                        this::pickJob),
                new Chip(filters.tier() == 0 ? all("tier") : Component.translatable(NAMES + "tier", filters.tier()),
                        filters.tier() != 0, () -> filter(old -> old.withTier((old.tier() + 1)
                                % (Definition.MAX_TIER + 1)))),
                new Chip(filters.state() == State.ALL ? all("state") : Component.translatable(KEY + "state."
                        + filters.state().name().toLowerCase(Locale.ROOT)),
                        filters.state() != State.ALL, () -> filter(old -> old.withState(next(old.state())))));
        int x = inner.x();
        int y = searchRow.bottom() + UiTheme.GAP;
        for (Chip chip : chips) {
            int w = Math.min(font.width(chip.label()) + 10, inner.width());
            if (x + w > inner.right()) {
                x = inner.x();
                y += CHIP + UiTheme.GAP;
            }
            addRenderableWidget(new UiButton(new UiRect(x, y, w, CHIP), chip.label(), chip.active()
                    ? UiButton.Style.CHIP_SELECTED : UiButton.Style.CHIP, button -> chip.action().run()));
            x += w + UiTheme.GAP;
        }
        countArea = new UiRect(x, y, inner.right() - x, CHIP);
        int listTop = y + CHIP + UiTheme.PADDING;
        list = addRenderableWidget(new EntryList(new UiRect(area.x() + 1, listTop,
                area.width() - (isCompact() ? 2 : 1), area.bottom() - listTop - 1)));
        list.setSelectable(true);
        list.setEmptyText(ClientWorkshop.entries().isEmpty() ? Component.translatable(KEY + "loading")
                : Component.translatable(KEY + "none"));
        list.setItems(visible);
        list.setMessage(count(visible.size()));
        selectRow();
        list.setScroll(listScroll);
    }

    /** The number of the buildings that the filters keep, and of all the buildings: "12 of 458". */
    private static Component count(int visible) {
        return Component.translatable(KEY + "count", visible, ClientWorkshop.entries().size());
    }

    /** A filter button. */
    private record Chip(Component label, boolean active, Runnable action) {
    }

    private static Component all(String filter) {
        return Component.translatable(KEY + "filter." + filter);
    }

    private static State next(State state) {
        return switch (state) {
            case ALL -> State.CHANGED;
            case CHANGED -> State.NEW;
            case NEW -> State.WARNINGS;
            case WARNINGS -> State.ALL;
        };
    }

    private void filter(UnaryOperator<WorkshopFilters> change) {
        filters = change.apply(filters);
        listScroll = 0;
        list = null;
        rebuild();
    }

    private static List<WorkshopEntry> visible() {
        return ClientWorkshop.entries().stream().filter(entry -> filters.accepts(entry, searchable(entry), text))
                .toList();
    }

    private void selectRow() {
        if (list == null) {
            return;
        }
        List<WorkshopEntry> items = list.items();
        int row = -1;
        for (int i = 0; i < items.size(); i++) {
            row = items.get(i).index() == selected ? i : row;
        }
        list.setSelectedIndex(row);
    }

    private void pickCulture() {
        pick("culture", withAll(Workshop.STYLES, WorkshopScreen::styleName, filters.culture()),
                value -> filter(old -> old.withCulture(value.orElse(null))));
    }

    private void pickType() {
        pick("type", withAll(types(), Workshop::typeName, filters.type()),
                value -> filter(old -> old.withType(value.orElse(null))));
    }

    private void pickJob() {
        pick("job", withAll(ClientWorkshop.jobs(), Workshop::jobName, filters.job()),
                value -> filter(old -> old.withJob(value.orElse(null))));
    }

    private static List<String> types() {
        return BuildingFiles.TYPES.stream().sorted().toList();
    }

    /** The choices of a filter: all, then the values by name. */
    private static List<Choice<Optional<String>>> withAll(Collection<String> values,
            Function<String, Component> label, @Nullable String current) {
        List<Choice<Optional<String>>> choices = new ArrayList<>();
        choices.add(new Choice<>(Optional.empty(), Component.translatable(KEY + "state.all"), current == null));
        choices(values, label, current).forEach(choice -> choices.add(new Choice<>(Optional.of(choice.value()),
                choice.label(), choice.current())));
        return choices;
    }

    private static List<Choice<String>> choices(Collection<String> values, Function<String, Component> label,
            @Nullable String current) {
        return values.stream().map(value -> new Choice<>(value, label.apply(value), value.equals(current)))
                .sorted(Comparator.comparing((Choice<String> choice) -> choice.label().getString(),
                        String.CASE_INSENSITIVE_ORDER)).toList();
    }

    private <T> void pick(String title, List<Choice<T>> choices, Consumer<T> select) {
        WorkshopPickScreen.open(this, Component.translatable(KEY + "pick." + title),
                Component.translatable(KEY + "pick.empty"), choices, select);
    }

    /** The list of the buildings. */
    private final class EntryList extends UiList<WorkshopEntry> {
        EntryList(UiRect rect) {
            super(rect);
        }

        @Override
        protected int rowHeight(WorkshopEntry item, int index) {
            return ROW;
        }

        @Override
        protected void renderRow(GuiGraphicsExtractor graphics, WorkshopEntry item, int index, UiRect rect,
                boolean hovered, boolean isSelected, int mouseX, int mouseY) {
            UiDraw.fill(graphics, rect, isSelected ? UiTheme.WOOD_RAISED : hovered ? UiTheme.WOOD_HOVER
                    : index % 2 == 0 ? UiTheme.WOOD_ROW : UiTheme.WOOD_DARK);
            if (item.changed()) {
                int color = !item.warnings().isEmpty() ? UiTheme.TEXT_BAD : item.created() ? UiTheme.TEXT_GOOD
                        : UiTheme.GOLD;
                UiDraw.fill(graphics, new UiRect(rect.x(), rect.y() + 2, MARK, rect.height() - 4), color);
            }
            int x = rect.x() + UiTheme.PADDING;
            int width = rect.right() - UiTheme.PADDING - x;
            int y = rect.y() + 3;
            UiText.draw(graphics, font, name(item), x, y, width, isSelected ? UiTheme.GOLD : UiTheme.TEXT);
            int second = y + UiTheme.LINE + 3;
            Component dimensions = Component.literal(item.width() + "×" + item.depth());
            int used = UiText.drawRight(graphics, font, dimensions, rect.right() - UiTheme.PADDING, second, width / 3,
                    UiTheme.TEXT_MUTED);
            UiText.draw(graphics, font, kind(item), x, second, width - used - UiTheme.GAP, UiTheme.TEXT_MUTED);
        }

        @Override
        protected void onSelect(WorkshopEntry item, int index) {
            selected = item.index();
            compactDetails = isCompact();
            rebuild();
        }

        @Override
        protected Component narration(WorkshopEntry item) {
            return name(item);
        }
    }

    // ------------------------------------------------------------------ details

    private void initDetails(UiRect area, WorkshopEntry entry) {
        UiRect buttons = new UiRect(area.x(), area.y() + DETAILS_HEADER, area.width(), UiTheme.CONTROL);
        int x = buttons.x();
        if (isCompact()) {
            UiRect back = new UiRect(x, buttons.y(), UiTheme.CONTROL, UiTheme.CONTROL);
            addRenderableWidget(UiButton.normal(back, Component.literal("←"), button -> {
                compactDetails = false;
                rebuild();
            }).setDetails(Component.translatable(KEY + "back")));
            x = back.right() + UiTheme.GAP;
        }
        x += menuButton(x, buttons.y(), "blocks", blockItems(entry)) + UiTheme.GAP;
        x += menuButton(x, buttons.y(), "definition", definitionItems(entry)) + UiTheme.GAP;
        Component teleport = Component.translatable(KEY + "teleport");
        int w = Math.min(font.width(teleport) + 12, buttons.right() - x);
        addRenderableWidget(UiButton.primary(new UiRect(x, buttons.y(), w, UiTheme.CONTROL), teleport,
                button -> {
                    send("teleport");
                    onClose();
                }));

        List<UiRow> rows = new ArrayList<>();
        for (Warning warning : entry.warnings()) {
            rows.add(UiRow.of(Component.literal("⚠ ").append(warning.text()).withColor(UiTheme.TEXT_URGENT),
                    Component.empty()));
        }
        Definition definition = entry.definition();
        rows.add(row("size", size(entry)));
        rows.add(row("type", Workshop.typeName(definition.type())));
        definition.job().ifPresent(job -> rows.add(row("job", Workshop.jobName(job))));
        rows.add(row("tier", Component.literal(String.valueOf(definition.tier()))));
        rows.add(row("culture", cultures(definition)));
        rows.add(row("palette", yesNo(definition.palette())));
        rows.add(row("door", yesNo(entry.door().isPresent())));
        rows.add(UiRow.heading(Component.translatable(KEY + "row.origin")));
        rows.add(row("author", orMissing(definition.author())));
        rows.add(row("source", orMissing(definition.source())));
        rows.add(row("license", orMissing(definition.license())));
        UiKeyValueList details = new UiKeyValueList(area.belowTop(buttons.bottom() - area.y(), UiTheme.PADDING));
        details.setItems(rows);
        addRenderableWidget(details);
    }

    private static UiRow row(String name, Component value) {
        return UiRow.of(Component.translatable(KEY + "row." + name), value);
    }

    private static Component yesNo(boolean value) {
        return Component.translatable(value ? "gui.yes" : "gui.no");
    }

    private static Component orMissing(String value) {
        return value.isBlank() ? Component.translatable(KEY + "missing").withColor(UiTheme.TEXT_URGENT)
                : Component.literal(value);
    }

    /** Adds a menu button. Returns its width. */
    private int menuButton(int x, int y, String name, List<UiMenu.Item> items) {
        Component label = Component.translatable(KEY + "menu." + name);
        Component closed = label.copy().append(MENU);
        int w = font.width(closed) + 10;
        addRenderableWidget(UiButton.normal(new UiRect(x, y, w, UiTheme.CONTROL), closed,
                button -> UiMenu.open(this, rectOf(button), label, items)));
        return w;
    }

    private static Component action(String name) {
        return Component.translatable(KEY + "action." + name);
    }

    private List<UiMenu.Item> blockItems(WorkshopEntry entry) {
        List<UiMenu.Item> items = new ArrayList<>();
        items.add(UiMenu.Action.of(action("load"), () -> pickSchematic(entry)));
        items.add(new UiMenu.Separator());
        for (String name : List.of("rotate", "up", "down", "fit", "door", "sign")) {
            items.add(UiMenu.Action.of(action(name), () -> send(name)));
        }
        items.add(new UiMenu.Separator());
        items.add(UiMenu.Action.danger(action("clear"), () -> confirm(entry, "clear")));
        items.add(entry.created() ? UiMenu.Action.danger(action("delete"), () -> confirm(entry, "delete"))
                : UiMenu.Action.danger(action("reset"), () -> confirm(entry, "reset")));
        return items;
    }

    /** Sends an action that removes the blocks of a plot, after a confirmation for a changed plot. */
    private void confirm(WorkshopEntry entry, String action) {
        confirm(entry, action, () -> send(action));
    }

    private void confirm(WorkshopEntry entry, String action, Runnable run) {
        if (!entry.changed() || entry.box().isEmpty()) {
            run.run();
            return;
        }
        UiDialog.builder(this, action(action)).message(Component.translatable(KEY + "confirm", name(entry))).danger()
                .confirm(action(action), run).open();
    }

    private void pickSchematic(WorkshopEntry entry) {
        List<Choice<String>> files = ClientWorkshop.schematics().stream().map(file -> new Choice<>(file,
                Component.literal(file), false)).toList();
        WorkshopPickScreen.open(this, Component.translatable(KEY + "pick.schematic"),
                Component.translatable(KEY + "pick.no_schematic"), files, file -> confirm(entry, "load", () -> {
                    CompoundTag data = new CompoundTag();
                    data.putString("File", file);
                    ClientWorkshop.send("load", entry.index(), data);
                }));
    }

    private List<UiMenu.Item> definitionItems(WorkshopEntry entry) {
        Definition now = entry.definition();
        List<UiMenu.Item> items = new ArrayList<>();
        items.add(UiMenu.Action.of(action("type"), () -> pick("type", choices(types(), Workshop::typeName, now.type()),
                type -> setType(entry, type))));
        items.add(UiMenu.Action.of(action("job"), () -> pickJobOf(entry)));
        items.add(UiMenu.Action.of(action("tier"), () -> pick("tier", choices(List.of("1", "2", "3"),
                tier -> Component.translatable(NAMES + "tier", tier), String.valueOf(now.tier())),
                tier -> define(entry, now.type(), now.job(), Integer.parseInt(tier), now.styles(), now.palette()))));
        items.add(UiMenu.Action.of(action("culture"), () -> pick("culture", Workshop.STYLES.stream()
                .map(style -> new Choice<>(style, Component.literal(now.styles().contains(style) ? "● " : "○ ")
                        .append(styleName(style)), now.styles().contains(style))).toList(),
                style -> toggleStyle(entry, style))));
        items.add(UiMenu.Action.of(action(now.palette() ? "palette_off" : "palette_on"), () -> define(entry,
                now.type(), now.job(), now.tier(), now.styles(), !now.palette())));
        items.add(new UiMenu.Separator());
        items.add(UiMenu.Action.of(action("origin"), () -> WorkshopTextScreen.open(this,
                Component.translatable(KEY + "pick.origin"), List.of(
                        new Field(Component.translatable(KEY + "row.author"), now.author()),
                        new Field(Component.translatable(KEY + "row.source"), now.source())),
                values -> origin(entry, values.get(0), values.get(1), now.license()))));
        items.add(UiMenu.Action.of(action("license"), () -> pick("license", choices(BuildingFiles.LICENSES,
                Component::literal, now.license()), license -> origin(entry, now.author(), now.source(), license))));
        items.add(UiMenu.Action.of(action("own"), () -> origin(entry, ClientWorkshop.author(), Definition.SOURCE,
                "CC-BY-4.0")));
        return items;
    }

    private void setType(WorkshopEntry entry, String type) {
        if (type.equals(Definition.JOB_POST)) {
            pickJobOf(entry);
        } else {
            Definition now = entry.definition();
            define(entry, type, Optional.empty(), now.tier(), now.styles(), now.palette());
        }
    }

    private void pickJobOf(WorkshopEntry entry) {
        Definition now = entry.definition();
        pick("job", choices(ClientWorkshop.jobs(), Workshop::jobName, now.job().orElse(null)),
                job -> define(entry, Definition.JOB_POST, Optional.of(job), now.tier(), now.styles(), now.palette()));
    }

    private static void toggleStyle(WorkshopEntry entry, String style) {
        Definition now = entry.definition();
        List<String> styles = new ArrayList<>(now.styles());
        if (!styles.remove(style)) {
            styles.add(style);
        }
        define(entry, now.type(), now.job(), now.tier(), styles, now.palette());
    }

    private static void define(WorkshopEntry entry, String type, Optional<String> job, int tier, List<String> styles,
            boolean palette) {
        Definition now = entry.definition();
        ClientWorkshop.send("define", entry.index(),
                new Definition(now.id(), type, job, tier, styles, now.culture(), now.pools(),
                        palette, now.author(), now.source(), now.license()).save());
    }

    private static void origin(WorkshopEntry entry, String author, String source, String license) {
        Definition now = entry.definition();
        ClientWorkshop.send("define", entry.index(), new Definition(now.id(), now.type(), now.job(), now.tier(),
                now.styles(), now.culture(), now.pools(), now.palette(), author, source, license).save());
    }

    /** Asks for the name of a new building. The filters give its type, its job, its tier and its culture. */
    private void openNew() {
        WorkshopTextScreen.open(this, Component.translatable(KEY + "pick.new"),
                List.of(new Field(Component.translatable(KEY + "row.name"), "")), values -> {
                    Optional<String> job = Optional.ofNullable(filters.job());
                    String type = job.isPresent() ? Definition.JOB_POST
                            : filters.type() == null || filters.type().equals(Definition.JOB_POST) ? "home"
                                    : filters.type();
                    Definition definition = new Definition(Identifier.withDefaultNamespace("new"), type, job,
                            Math.max(1, filters.tier()), List.of(filters.culture() == null ? BuildingFiles.BASE
                                    : filters.culture()), Optional.empty(), Map.of(), false, ClientWorkshop.author(),
                            Definition.SOURCE, "CC-BY-4.0");
                    CompoundTag data = new CompoundTag();
                    data.putString("Name", values.get(0));
                    data.put("Definition", definition.save());
                    ClientWorkshop.send("create", -1, data);
                });
    }

    @Override
    protected void renderBody(GuiGraphicsExtractor graphics, UiRect body, int mouseX, int mouseY, float partialTick) {
        if (list != null) {
            Component count = count(list.items().size());
            if (font.width(count) <= countArea.width()) {
                UiText.drawRight(graphics, font, count, countArea.right(), UiText.textY(countArea),
                        countArea.width(), UiTheme.TEXT_MUTED);
            }
        }
        if (detailsArea.width() == 0) {
            return;
        }
        Optional<WorkshopEntry> entry = selection();
        if (entry.isEmpty()) {
            UiText.drawCentered(graphics, font, Component.translatable(KEY + "select"), detailsArea,
                    UiTheme.TEXT_MUTED);
            return;
        }
        UiText.draw(graphics, font, name(entry.get()), detailsArea.x(), detailsArea.y(), detailsArea.width(),
                UiTheme.GOLD);
        UiText.draw(graphics, font, Component.translatable(NAMES + (entry.get().created() ? "state.new"
                : entry.get().changed() ? "state.changed" : "state.same")), detailsArea.x(),
                detailsArea.y() + UiTheme.LINE + 3, detailsArea.width(), UiTheme.TEXT_MUTED);
    }
}
