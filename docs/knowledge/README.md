# Design knowledge base

This folder keeps the design knowledge of the project: rules, numbers and sources for the buildings, the villages, the
screens and the gameplay. Read the page of your subject before you design something, and use its checklist before you
open a pull request.

| Page | Use it for |
|---|---|
| [village-houses.md](village-houses.md) | The shape, the roof, the front, the materials and the inside of a building |
| [village-layout.md](village-layout.md) | Streets, plots, landmarks, land use and life of a village |
| [interfaces.md](interfaces.md) | Screens, HUD panels, toasts, dialogs, colors and texts |
| [game-design.md](game-design.md) | Quests, reputation, raids and the first hour |

| Tool | Use |
|---|---|
| [`measure_buildings.py`](measure_buildings.py) | Measures the front, the roof and the contrast of each building of the catalogue |
| [`block-colors.json`](block-colors.json) | The lightness, the chroma, the grain and the mean color of the building blocks |

## How to read a rule

Each rule has a mark that tells how strong it is.

| Mark | Meaning |
|---|---|
| **[S]** | A source says it. The link is next to the rule or in the section "Sources" of the page. |
| **[M]** | A measurement of this repository or of the game files shows it. |
| **[P]** | A proposal for Folkhold. It comes from the sources and from judgment. No playtest shows it. |

A rule is advice. The decisions of the owner and the documents [`design.md`](../design.md) and
[`ui-framework.md`](../ui-framework.md) have priority. A page that disagrees with them tells it.

## How to add knowledge

- Put a rule in the page of its subject, with a mark. Give the link of the source for **[S]**, and the method for
  **[M]**.
- Write what a reader must do, not only what the source says.
- A study with options and costs goes into [`docs/research`](../research). This folder keeps only the rules that stay
  true after the study.
- No text and no image of a source goes into the repository. Write the rule in your own words and link the source.
