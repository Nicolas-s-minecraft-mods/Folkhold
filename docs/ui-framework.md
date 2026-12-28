# UI framework

The core mod has a small framework for the screens of all Folkhold mods: `io.github.nicolasgoyon.folkhold.core.client.ui`. All screens use the same look, "wood and parchment": a dark wood frame for the navigation, a light parchment for what the player reads.

The classes are client classes. Only client code (screens, HUD, network handlers that open a screen) uses them.

## Rules

- **Sizes.** A screen works at the minimum size of 320 × 240 GUI pixels (a panel of 308 × 228 pixels). It can use more space when it is available. The vanilla font has a line of 9 pixels.
- **Texts.** All texts come from translation keys, in English and in French. A French text is often 15 % to 30 % longer. A text that does not fit ends with "…". A button shows its complete label in its tooltip. The other elements (lists, cards, HUD) do not show the cut part: give them the space for the French text.
- **No pause.** The screens do not pause the game, and the game stays visible behind the panel. Keep the screens compact.
- **Server data.** The server owns all data. A button sends an action to the server. Then it shows the waiting state until the answer comes (`UiButton.setPending`). When the server does not answer, the waiting state stops after 5 seconds and the status line tells it.
- **Colors.** A color never gives a meaning alone: add a word or a glyph (✓, ✕, ▲, ●).
- **Contrast.** A text has a contrast of 4.5 or more with its background, and the edge of a control has 3 or more (`UiContrast`). `TEXT_FAINT` is only for a control that is not available, for a separator or for a hint.
- **Dangerous actions** need a confirmation (`UiDialog`).
- **Keyboard.** Escape closes, Tab moves the focus, Enter clicks the focused button, the left and right arrow keys change the section tabs. When the player uses the keyboard, the section tabs have the focus first. A screen with no tabs starts with no focus.

## Classes

| Class | Use |
| --- | --- |
| `UiTheme` | The colors and the sizes. |
| `UiTone` | The meaning of a badge, a status line or a toast: gold, good, warning, bad, information, neutral, muted. |
| `UiReputation` | The colors and the glyph of each reputation tier. |
| `UiRect` | A rectangle and its cuts: `inset`, `top`, `belowTop`, `left`, `afterLeft`, `column`, `row`, `centered`. |
| `UiContrast` | The contrast ratio of two colors, and a lighter color that is readable on a dark background (the names of the factions). |
| `UiText` | Texts with "…", wrapped texts. |
| `UiDraw` | Frames, boxes, dashed outlines, progress bars, segment bars, badges, chips, banners, item icons, scroll bars. |
| `UiButton` | Button: normal, primary, dangerous, menu row, chip. Disabled with a reason (tooltip). Waiting state. |
| `UiHoldButton` | Dangerous button that the player holds for a time. |
| `UiTabs` | Tab bar. When the labels do not fit in one row, `UiTabs.rows` gives the number of rows for a full label in each tab. The caller makes the tab bar this high. When the labels do not fit in the maximum number of rows, the tabs share one row, and a cut label shows in a tooltip. |
| `UiTextField` | Text field. |
| `UiList` | List of rows that scrolls. Optional selection. Empty state. |
| `UiKeyValueList`, `UiRow`, `UiMeter` | List of label-value rows, with headings and meters. When the label and the value do not fit on one line at the normal size, the label wraps on up to 2 lines and the value goes on the next line (`UiKeyValueList.textLines`). |
| `UiScreen` | Base screen: panel, header (banner, title, subtitle, badges, close button), body, status line, footer hint. |
| `UiOverlay` | Base of a screen above another screen. |
| `UiMenu` | Drop-down menu: actions, value fields, separators. |
| `UiDialog` | Confirmation dialog: click, hold, or type the name. |
| `UiToast` | Toast: a parchment note at the top right, with the glyph of its tone. It replaces a chat message. The title has 2 lines at most, the text 3 lines at most. |

## A new screen

```java
public class ExampleScreen extends UiScreen {
    private int tab;

    public ExampleScreen(Component title) {
        super(title);
    }

    @Override
    protected List<Badge> badges() {
        return List.of(Badge.of(Component.translatable("screen.example.level", 7), UiTone.GOLD));
    }

    @Override
    protected void initBody(UiRect body) {
        UiRect inner = body.inset(UiTheme.PADDING);
        UiTabs tabs = addRenderableWidget(new UiTabs(inner.top(UiTheme.CONTROL), labels(), tab, index -> {
            tab = index;
            rebuildWidgets();
        }));
        setSectionTabs(tabs);
        UiKeyValueList rows = addRenderableWidget(new UiKeyValueList(inner.belowTop(UiTheme.CONTROL, 4)));
        rows.setItems(rowsOf(tab));
        addRenderableWidget(UiButton.primary(inner.bottomPart(UiTheme.CONTROL).left(120),
                Component.translatable("example.action"), button -> {
                    button.setPending(true);
                    PacketDistributor.sendToServer(new ExampleActionPayload());
                }));
    }
}
```

- The game calls `init` again after a resize and after an overlay closes. Keep the state of the screen in fields (the selected tab, the scroll, the text of a field) and make the widgets again from it.
- `isCompact()` is true for a small panel: show a shorter layout.
- `setPrevious(screen)` gives the screen a back button in the header. The back button opens the previous screen again, and the close button closes all. For example, the caravans and quests screen of the admin screen, and the quest board opened from the village heart.
- `UiText.draw`, `drawRight`, `drawLeft` and `drawCentered` draw a text that is a little too wide at a smaller size (down to 75 %). They cut it with "…" only below this size. A text with more words (consequences, notes, descriptions) wraps on more lines (`UiText.wrap`, `drawWrapped`). A text of parts with "·" between them wraps between its parts (`UiText.splitParts`).
- Draw the content that is not a widget in `renderBody`. It is behind the widgets.
- `showStatus(text, tone)` shows the result of an action in the screen, in place of a chat message. The status line takes the place of the footer hint for some seconds, so it covers no widget of the body. A screen with no footer hint shows the status line at the bottom of the body.
- A menu or a dialog is a screen above its parent. A network handler that updates or replaces the parent finds it below the overlays with `UiOverlay.rootScreen()`.
- A widget does not change the screen and does not send a packet in a render method. A hold button ends its hold in `tick()`: `UiScreen` and `UiOverlay` call it on each game tick.
- The client forgets the state of a world when the player leaves it (`FolkholdWorldClient.onLoggingOut`). A static field that keeps a state between two openings of a screen needs a `clear()` method, and `onLoggingOut` calls this method.
- A menu action runs after the parent screen made its widgets again. If the action changes the state of the screen, call `rebuildWidgets()` in the action.

## A drop-down menu

```java
UiMenu.open(this, buttonRect, title, List.of(
        UiMenu.Action.of(Component.translatable("example.teleport"), this::teleport),
        new UiMenu.Value(Component.translatable("example.level"), "8", text -> text.matches("\\d{0,2}"),
                text -> setLevel(Integer.parseInt(text))),
        new UiMenu.Separator(),
        UiMenu.Action.danger(Component.translatable("example.ruin"), this::confirmRuin)));
```

## A confirmation dialog

```java
UiDialog.builder(this, Component.translatable("example.ruin.title", name))
        .danger()
        .tag(Component.translatable("example.admin"))
        .message(Component.translatable("example.ruin.message"))
        .typeToConfirm(name)
        .confirm(Component.translatable("example.ruin"), () -> send("ruin"))
        .open();
```

- `hold(millis)`: the player holds the confirm button.
- `parchment()`: the parchment look (with `danger()`, a red band with the title).
- `comparison(before, after)`: a "before → after" comparison, for example the reputation.
- `bullet(text)`: one consequence of the action.
