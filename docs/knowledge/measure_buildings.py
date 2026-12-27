"""Measures the look of the catalogue buildings. Python standard library only.

Usage: python3 docs/knowledge/measure_buildings.py [--check] [--palette=<biome>] [name ...]

The script reads the metadata files and the structure files of the catalogue. It prints one Markdown row for each
building, for the default palette of the building, or for the palette of a biome (plains, birch, savanna, desert,
swamp). With --check, it prints only the buildings that are outside a target
of docs/knowledge/village-houses.md. The targets are advice: the script always ends with the exit code 0.
"""
import collections
import json
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools" / "structures"))
import nbt  # noqa: E402

COLORS = json.loads((ROOT / "docs/knowledge/block-colors.json").read_text(encoding="utf-8"))
DATA = ROOT / "world/src/main/resources/data/folkhold_world"
SHAPES = ("_stairs", "_slab", "_wall", "_fence_gate", "_fence", "_trapdoor", "_door", "_button", "_pressure_plate",
          "_pane", "_planks", "_wood", "_log")
# Blocks that do not make a surface: the eye goes through them or past them.
LOOSE = frozenset("""air torch lantern sign banner chain rail carpet button plate ladder campfire candle candles flower
    flowers poppy dandelion tulip daisy bluet allium cornflower rose peony lilac fern vine vines potted wheat carrots
    potatoes beetroots sapling azalea berry cane scaffolding void jigsaw orchid valley torchflower
    mushroom blossom roots cobweb cocoa hook""".split()) | {"short_grass", "tall_grass"}
OPENINGS = ("glass", "_door", "iron_bars")
# The height of the storey that a player sees at eye level, from the floor.
STOREY = 4
MAX_FLAT = 0.75
MAX_WALL = 0.60
MAX_ROOF = 0.85
MIN_OPENINGS = 0.08
MIN_CONTRAST = 15
# The types with a closed front. A market or a workshop has open bays in place of windows.
CLOSED = ("home", "tavern")


def material(name):
    """Returns the material of a block: oak_stairs and oak_planks are the same material, oak. The bark of a log is a
    material of its own, because it is darker than the planks."""
    name = name.split(":")[-1]
    if not name.startswith("stripped_") and name.endswith(("_log", "_wood")):
        return name.rsplit("_", 1)[0] + "_bark"
    for shape in SHAPES:
        if name.endswith(shape):
            name = name[:-len(shape)]
            break
    return name.replace("stripped_", "").removesuffix("s")


def is_surface(name):
    name = name.split(":")[-1]
    return name not in LOOSE and LOOSE.isdisjoint(name.split("_"))


def lightness(names):
    """Returns the mean lightness (0 to 100) of the materials that block-colors.json has, or None."""
    values = [COLORS[name]["lightness"] for name in names if name in COLORS]
    return sum(values) / len(values) if values else None


def top_share(names):
    """Returns the most frequent name and its share."""
    if not names:
        return "-", 0.0
    name, count = collections.Counter(names).most_common(1)[0]
    return name, count / len(names)


def measure(meta):
    template = nbt.read_template(DATA / "structure" / (meta["structure"].split(":")[1] + ".nbt"))
    size_x, size_y, size_z = template.size
    ground = meta.get("ground_y", 0)
    solid = {pos: name for pos, name in blocks(template) if is_surface(name)}
    tops = {}
    for (x, y, z) in solid:
        tops[x, z] = max(y, tops.get((x, z), -1))
    roof = {column: y for column, y in tops.items() if y >= ground + 3}
    roofs = [material(solid[x, y, z]) for (x, z), y in roof.items()]
    roof_name, roof_share = top_share(roofs)

    side = meta["entrance"]["side"]
    across = size_x if side in ("north", "south") else size_z
    deep = size_z if side in ("north", "south") else size_x
    hits = []
    for u in range(across):
        for y in range(ground, ground + STOREY):
            for depth in range(deep):
                pos = {"north": (u, y, depth), "south": (u, y, size_z - 1 - depth),
                       "west": (depth, y, u), "east": (size_x - 1 - depth, y, u)}[side]
                if pos in solid:
                    hits.append((depth, solid[pos]))
                    break
    _, flat = top_share([depth for depth, _ in hits])
    walls = [material(name) for _, name in hits if not any(word in name for word in OPENINGS)]
    wall_name, wall_share = top_share(walls)
    openings = sum(any(word in name for word in OPENINGS) for _, name in hits) / max(1, len(hits))
    light = lightness(roofs), lightness(walls)
    return {
        "name": meta["structure"].split("/")[-1], "type": meta["type"], "styles": "/".join(meta["styles"]),
        "size": f"{across} x {deep}", "height": max(tops.values()) - ground + 1,
        "roof": roof_name, "roof_share": roof_share, "wall": wall_name, "wall_share": wall_share,
        "contrast": None if None in light else light[1] - light[0], "flat": flat, "openings": openings, "materials": len({material(name) for name in solid.values()}),
    }


def blocks(template):
    return ((pos, key[0]) for pos, (key, _) in template.blocks.items())


def problems(row):
    out = []
    if row["flat"] > MAX_FLAT:
        out.append("flat front")
    if row["wall_share"] > MAX_WALL:
        out.append("one wall material")
    if row["roof_share"] > MAX_ROOF:
        out.append("one roof material")
    if row["contrast"] is not None and abs(row["contrast"]) < MIN_CONTRAST:
        out.append("roof near the wall")
    if row["type"] in CLOSED and row["openings"] < MIN_OPENINGS:
        out.append("few openings")
    return out


def main(args):
    check = "--check" in args
    palette = next((arg.split("=", 1)[1] for arg in args if arg.startswith("--palette=")), None)
    names = [arg for arg in args if not arg.startswith("--")]
    rows = []
    for path in sorted((DATA / "folkhold/buildings/catalogue").rglob("*.json")):
        meta = json.loads(path.read_text(encoding="utf-8"))
        if "structure" in meta and "entrance" in meta and (not names or path.stem in names):
            meta["structure"] = meta.get("variants", {}).get(palette, meta["structure"])
            rows.append(measure(meta))
    print("| Building | Type | Styles | Front x depth | Height | Main roof material | Main wall material of the front "
          "| Wall minus roof | Flat part of the front | Openings | Materials | Outside a target |")
    print("|---|---|---|---|---|---|---|---|---|---|---|---|")
    for row in rows:
        found = problems(row)
        if found or not check:
            contrast = "-" if row["contrast"] is None else f"{row['contrast']:+.0f}"
            print(f"| {row['name']} | {row['type']} | {row['styles']} | {row['size']} | {row['height']} "
                  f"| {row['roof']} {row['roof_share']:.0%} | {row['wall']} {row['wall_share']:.0%} "
                  f"| {contrast} | {row['flat']:.0%} | {row['openings']:.0%} | {row['materials']} | {', '.join(found) or '-'} |")


if __name__ == "__main__":
    main(sys.argv[1:])
