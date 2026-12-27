# Panels and interfaces

This page gives the rules to design a screen, a HUD panel, a toast or a dialog. The classes and the fixed rules are in
[`ui-framework.md`](../ui-framework.md). The marks **[S]**, **[M]** and **[P]** are in the
[README](README.md#how-to-read-a-rule).

## The 8 rules with the most effect

1. **Write the question of the player first.** A screen answers 1 main question. The answer has the best place and the
   largest size. Remove the data that answers no question. **[S]**
2. **Show the answer before the click.** Put the state on the row, the card or the badge. Keep the details for the
   second level. **[S]**
3. **Give 1 primary button to each view.** The other buttons are quiet. **[P]**
4. **Answer each click in 0.1 s,** also when the server is slow. Change the look of the button at once. **[S]**
5. **Tell why an action is not possible, and what to do.** "Needs reputation 20 (you have 12)" is better than a grey
   button. **[S]**
6. **Keep a contrast of 4.5 for each text,** and 3 for a text that is not available. **[S]**
7. **Do not give a meaning with a color alone.** Add a glyph or a word. **[S]**
8. **Test with real texts, in French, at the smallest size.** Example data hides the problems. **[S]**

## State of the theme

### Contrast

The method is the contrast ratio of WCAG, with the colors of `UiTheme`, `UiTone` and `UiReputation`. **[M]** The
target for a text is 4.5. The target is 3 for a control that is not available, and for a large text (36 pixels or more
at 1080p on a PC). **[S]**

| Text | Background | Ratio | Result |
|---|---|---|---|
| `TEXT` | `WOOD`, `WOOD_RAISED`, `WOOD_HOVER` | 13.6, 10.8, 8.8 | Good |
| `TEXT_MUTED` | `WOOD`, `WOOD_RAISED` | 6.4, 5.1 | Good |
| `TEXT_MUTED` | `WOOD_HOVER` | 4.2 | A little low |
| `TEXT_FAINT` | `WOOD`, `WOOD_DARK`, `DISABLED` | 3.6, 3.9, 3.3 | Good only for a control that is not available |
| `TEXT_FAINT` | `WOOD_RAISED` | 2.9 | Too low |
| `INK`, `INK_MUTED` | `PARCHMENT` | 11.6, 4.9 | Good |
| `INK_FAINT` | `PARCHMENT`, `PARCHMENT_LIGHT` | 3.9, 4.4 | Good only for a control that is not available |
| `TEXT_ON_GILT` | `GILT` | 6.0 | Good |
| Badges of `UiTone` | Their background | 5.9 to 10.8 | Good |
| Chips of `UiReputation` | Their background | 4.4 (neutral) to 9.2 | Good. Neutral is at the limit. |

Findings and proposals:

- `TEXT_FAINT` is also the color of information: the names of the villages that are not active in the journal and in
  the admin screen, and small notes. A player must read them. Use `TEXT_MUTED` there, and keep `TEXT_FAINT` for the
  controls that are not available and the separators. **[P]**
- `#968B78` gives 5.0 on `WOOD`, 4.0 on `WOOD_RAISED` and 4.6 on `DISABLED`. It can replace `TEXT_FAINT` in all its
  uses. **[M]** for the ratios. But it is near `TEXT_MUTED`, thus the 2 levels become difficult to separate. **[P]**
- **The edges are weak.** `WOOD_EDGE` has 1.5 on `WOOD_RAISED` and 1.9 on `WOOD`. `PARCHMENT_EDGE` has 1.4 on
  `PARCHMENT`. **[M]** A control must be clearly different from its background. **[S]** `#94764F` gives 4.0 on `WOOD`
  and 3.2 on `WOOD_RAISED`. **[M]** Use it for the edge of a button, and keep the quiet edge for the lines between 2
  parts. **[P]**
- **The square mark of a toast is weak on parchment.** Warning 1.6, gold 2.2, information 2.3, good 3.0. **[M]** Put
  the mark on a small wood square, or use a dark glyph in the mark. The glyph also gives the tone with no color.
  **[P]**

### HUD on a bright world

The background of a HUD panel (`HUD`) has an opacity of 62 %. The world behind it changes. The contrast must be good
on the worst background. **[S]**

| Text on the HUD panel | Snow, now | Sand, now | Grass, now | Snow, at 80 % |
|---|---|---|---|---|
| `TEXT` | 4.7 | 6.2 | 7.6 | 9.4 |
| `TEXT_MUTED` (the village and the market day) | 2.2 | 2.9 | 3.6 | 4.4 |
| Hostile (`UiReputation`) | 2.2 | 2.9 | 3.6 | 4.4 |

The second lines of the territory panel are difficult to read by day on each of these backgrounds. **[M]** An opacity
of 80 % (`0xCC0A0805`) brings them to about 4.5, also over snow. A client option for the opacity helps the players who
want to see more of the world. **[P]**

### Color vision

A simulation of the 2 types of red-green color blindness (Machado 2009, full severity) gives the distance between the
colors. **[M]** Below about 15, 2 colors are difficult to separate in small areas. **[P]**

- The badge borders for good, bad and gold are near each other. The toast marks and the reputation colors for hostile
  and friend are also near.
- The words and the glyphs of the badges and of the reputation chips solve this. Do not remove them to win space.
- The mark of a toast has only a color. Give it a glyph: ✓, !, ✕ or i. **[P]**

## Size and text

### Size of the text

- On a PC, a text is 18 pixels high or more at 1080p. The height goes from the top of the tallest letter to the bottom
  of the lowest letter. The player can scale the text to 200 %. **[S]**
- The vanilla font has 8 to 9 GUI pixels between these 2 lines. Thus at 1080p: **[M]**

| GUI scale | Normal text | Text at 75 % (`UiText.MIN_SCALE`, quest HUD) |
|---|---|---|
| 2 | 16 to 18 pixels | 12 to 14 pixels: too small |
| 3 | 24 to 27 pixels | 18 to 20 pixels: at the limit |
| 4 (automatic at 1080p) | 32 to 36 pixels | 24 to 27 pixels: good |

- A pixel font is sharp only when 1 pixel of the font is a whole number of screen pixels. At 75 %, this is true for
  the GUI scale 4 only. At the scales 2 and 3, one pixel becomes 1.5 or 2.25 screen pixels, and the letters have lines
  of different widths. **[M]**
- Thus prefer these solutions, in this order: a shorter text, a line break, a wider column, and the smaller size last.
  **[P]**
- At 854 × 480, the automatic GUI scale is 2. The panel then has 427 × 240 GUI pixels. Test this size first. **[M]**

### Longer French texts

The texts of `world` (1345 keys) give these ratios of the French length to the English length: **[M]**

| Length of the English text | Median | 1 text of 10 is longer than |
|---|---|---|
| 1 to 10 characters | 1.12 | 1.70 |
| 11 to 20 | 1.12 | 1.57 |
| 21 to 40 | 1.11 | 1.36 |
| 41 to 80 | 1.11 | 1.33 |

- The short labels are the risk: tabs, buttons, badges and column titles. Keep 70 % of free space for a label of 1 or
  2 words. For a sentence, 35 % is sufficient. **[P]** The rule of 15 % to 30 % is correct for sentences only.
- Do not use an abbreviation to make a text fit. **[S]**

### Words

- Use sentence case, not capitals. **[S]**
- A button is a verb with its object: "Accept the quest", "Abandon the quest". Do not use "OK" or "Yes". **[S]**
- Put the number first in a list that the player compares: "12 wheat", with the numbers on one right edge. **[P]**
- Use the same word for the same thing in the screens, the quests, the toasts and the commands. **[S]**
- Align the text to the left. Center only a title or a label of a button. **[S]**
- A line has 80 characters at most. **[S]** On parchment, 45 to 60 characters read better. **[P]**

## Layout

- **1 screen, 3 levels.** Level 1: the state (title, badges, 1 sentence). Level 2: the list or the cards. Level 3: the
  details of the selected row. The player goes down only when he wants to. **[P]**
- **List and details side by side.** The player keeps the list when he reads the details. On a small panel, the
  details replace the list, with a back button. The journal and the quest board do this.
- **Group with space, then with a background, then with a line.** A box in a box in a box is noise. Use 1 level of
  boxes. **[P]**
- **Use 2 spaces only:** `GAP` in a group and 2 × `PADDING` between 2 groups. When all the spaces are equal, the
  player sees no groups. **[P]**
- **Wood is for the navigation, parchment is for the text.** Do not put a control of the navigation on parchment.
- **Hide a tab with no content,** or tell in the tab what brings the content. **[P]**
- **5 tabs or less in a row.** With more tabs, group them, or use a list at the left. **[P]**
- **Do not put important data in the last tab.** The player does not find it. **[S]** Show it on level 1 as a badge or
  as 1 line.

## Components

### Buttons

| State | Look |
|---|---|
| Normal, hover, pressed, focus | 4 different looks. The hover changes the background and the text, not the size. |
| Waiting | At once after the click: the spinner and "…". Do not move the label. |
| Not available | A reason in words next to the button, or in the tooltip when there is no space. A lock or a word, not only grey. **[S]** |

- The limits of the response time are 0.1 s (immediate), 1 s (the player feels the delay) and 10 s (the player
  leaves). **[S]** After 1 s, tell what the screen waits for. **[P]**
- `UiButton` stops the waiting state after 5 s. At this time, show a status line: "No answer from the server. Try
  again." A button that silently becomes normal looks like a success or a bug. **[P]**

### Dangerous actions

Use the level that fits the damage: **[S]** for the levels, **[P]** for the examples.

| Damage | Protection | Example |
|---|---|---|
| The player can undo it | None. Show the result, with an undo if possible | A filter, a mark on the map |
| Loss of a small progress | A dialog that names the loss | Abandon a quest |
| Loss that changes the relation with a village | Hold the button, with the comparison before and after | Pillage a bank |
| Loss of a village or of the world data | Type the name | Ruin a village (admin) |

- Do not ask for a confirmation of a routine action. The player learns to click without reading. **[S]**
- The title names the action and its target. The body gives the effect in numbers. **[S]**
- The safe button has the focus when the dialog opens. **[S]**

### Tooltips

- A tooltip explains. It does not hold data that the player needs to decide. **[P]**
- Give the reason of a number: "Reputation 42 = quests 30 + trade 15 − damage 3". This one line answers most
  questions. **[P]**
- Put a mark on the words that have an explanation, and use the same mark everywhere. Crusader Kings III puts the game
  words in blue, and each explanation can hold other game words. **[S]** For Folkhold, 1 level is sufficient. **[P]**

### Lists and cards

- A row shows 1 icon, 1 title, 1 state at the right, and 1 quiet line at most. **[P]**
- Show the product of a workshop as an icon on its row. The player knows the use before the click. **[S]**
- A specific icon for each problem is better than a general "!". **[S]** For a village: no bed, no food, no tool, a
  blocked path, an enemy.
- Put the problems first, then sort by name or distance. **[P]**
- An empty list tells what brings the first element: "No quest here. The village posts new quests each morning."
  **[P]**

### Quests

- Show the title, the goal and the progress with no click. **[S]**
- A row of an offer gives 4 facts: what to do, where (distance and direction), what I get, how long I have. **[P]**
- When the player makes progress, change the row for a short time and play a sound. **[S]**
- When all the goals are complete, tell the next step: "Return to Ashford, 240 blocks north". **[P]**
- Tell the player when he is near the end of a quest or of its time. **[S]** Not with the color only.
- Do not leave a player with no quest and no information about the next one. **[S]**

### HUD

- The HUD shows only what changes the next action of the player. **[S]** Examples: the distance, the time, the danger.
- Show a panel when it is useful, then hide it. The controls of a horse appear only near the horse. **[S]**
- 1 corner for each subject, with no jump. The middle of the screen is for the fight. **[P]**
- A fact can be in the world and not in the HUD: a bell, smoke, a banner, a guard who shouts. Ask first if the
  characters could see it. **[S]** for the question, **[P]** for the examples.
- A sound that matters also has a visible sign, and the opposite. **[S]**

### Toasts

- A toast is for an event that the player did not start. The result of a click goes in the status line. **[P]**
- 1 title, 1 fact, 1 action at most. Group the events of the same type: "3 caravans arrived". **[P]**
- Keep the event in the journal. A player in a fight does not read a toast. **[P]**

## Style: wood and parchment

- The style is in the frame, the header and the seals. The area with the text stays plain. **[P]**
- Offer a plain option for each decorative font. **[S]** The vanilla font is already plain, thus keep it for all the
  texts, also with a decorated title. **[P]**
- Use 1 gold thing for each view: the active tab or the primary button. When all the edges are gold, gold tells
  nothing. **[P]**
- Give each faction its color in the banner and the seal only. A text in a faction color can fail the contrast.
  **[P]**
- Wax red is for danger and for a seal. Do not use it for a normal title. **[P]**

## Accessibility

- Each control works with the keyboard, and the focus is visible.
- The narrator reads a glyph with its Unicode name ("quadrant circle"). Give the narration a word in place of the
  glyph. **[S]** This concerns the spinner of `UiButton` and the glyphs of `UiReputation`.
- Nothing blinks more than 3 times in 1 s. **[P]**
- Obey the vanilla options: the time of the notifications, the GUI scale, the background of the texts. `UiToast` obeys
  the time of the notifications.

## Checklist

1. I can say the question that the screen answers, in 1 sentence. The answer is visible in 3 s with no click.
2. The screen has 1 primary button.
3. Each text has a contrast of 4.5, and 3 when it is not available. The colors come from `UiTheme`.
4. The image in grey still gives each meaning.
5. Images at 854 × 480 and 1920 × 1080, in French and in English, with the longest real texts. No text is cut.
6. The images show the empty state, the waiting state, the error, and a list with many rows.
7. Each button that is not available gives its reason and the next step.
8. Each dangerous action names its loss.
9. The Tab key goes through the controls in the order of the reading.

## Sources

| Source | Used for |
|---|---|
| [Xbox guideline 101: text](https://devdocs.xbox.com/build/game-principles/accessibility/xag-deep-dives/xag-101-text-display.md) | Size, line length, sentence case, plain font |
| [Xbox guideline 102: contrast](https://learn.microsoft.com/en-us/gaming/accessibility/xbox-accessibility-guidelines/102) | 4.5 and 3, HUD on a background that changes |
| [Xbox guideline 103: other channels](https://learn.microsoft.com/en-gb/gaming/accessibility/xbox-accessibility-guidelines/103) | Color, glyphs, narration, sounds |
| [Nielsen Norman Group: heuristics in games](https://www.nngroup.com/articles/usability-heuristics-applied-video-games/) | State, consistency, errors, minimal HUD |
| [Nielsen Norman Group: response times](https://www.nngroup.com/articles/website-response-times/) | 0.1 s, 1 s, 10 s |
| [Nielsen Norman Group: confirmation dialogs](https://www.nngroup.com/articles/confirmation-dialog/) | Labels, default button, typed name |
| [Smashing Magazine: dangerous actions](https://www.smashingmagazine.com/2024/09/how-manage-dangerous-actions-user-interfaces) | Levels of protection |
| [Game Developer: design axioms, data](https://www.gamedeveloper.com/design/design-axioms-for-game-ui-s-part-i-data) | Main data first, real data in the tests |
| [Game Developer: quest design](https://www.gamedeveloper.com/design/clearly-and-considerately-ux-designing-of-quest) | Goals and progress with no click |
| [Crusader Kings III: tooltips and tutorials](https://admin-forum.paradoxplaza.com/forum/developer-diary/ck3-dev-diary-16-tutorials-and-tooltips-and-encyclopedias-oh-my.1345581) | Game words, advice, encyclopedia |
| [Foundation: development log 21](https://www.polymorph.games/foundation/news/?p=2327) | Specific problem icons, product icons |
| [Moonlit Development: RimWorld](https://moonlitdevelopment.squarespace.com/development-blog/2017/12/25/the-designers-folder-rimworlds-at-a-glance-user-interface-elements) | State on the card with no click |
| [Fagerholt and Lorentzon: Beyond the HUD](https://publications.lib.chalmers.se/records/fulltext/111921.pdf) | Information in the world or in the HUD |
| [W3C: text size in translation](https://www.w3.org/International/articles/article-text-size/index.en) | Longer texts, abbreviations |
