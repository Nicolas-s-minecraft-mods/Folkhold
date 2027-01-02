"""Writer and reader of Litematica schematic files (.litematic). Python standard library only.

The writer writes the Litematica format version 6 with one region:

- The root has `Version`, `SubVersion`, `MinecraftDataVersion`, `Metadata` and `Regions`.
- The region is at the position 0 0 0 and has the size of the template. Its name is the name of the schematic.
- `BlockStatePalette` starts with air. A position of the template with no block is air.
- `BlockStates` is an array of longs with the palette index of each position, in the order
  `x + z * size_x + y * size_x * size_z`. Each index has `max(2, bits of (palette size - 1))` bits. An index can
  start in one long and end in the next long.
- `TileEntities` has the block entity data of the template, with the position of the block in `x`, `y` and `z`.

A file of the writer has no time: `TimeCreated` and `TimeModified` get the value of the argument `time`. Thus a second
run of a generator gives the same bytes.
"""
import nbt

VERSION = 6
SUB_VERSION = 1
AIR = ("minecraft:air", ())


def bits_for(palette_size):
    """The bits of each palette index for a palette of palette_size states."""
    return max(2, (palette_size - 1).bit_length())


def pack(values, bits):
    """Packs the values into signed 64-bit longs with the bit layout of Litematica."""
    data = [0] * ((len(values) * bits + 63) // 64)
    for i, value in enumerate(values):
        start = i * bits
        first, offset = start >> 6, start & 63
        data[first] |= (value << offset) & 0xFFFFFFFFFFFFFFFF
        if offset + bits > 64:
            data[first + 1] |= value >> (64 - offset)
    return [d - (1 << 64) if d >= 1 << 63 else d for d in data]


def unpack(data, count, bits):
    """The count values of an array of signed longs with the bit layout of Litematica."""
    raw = [d & 0xFFFFFFFFFFFFFFFF for d in data]
    mask = (1 << bits) - 1
    values = []
    for i in range(count):
        start = i * bits
        first, offset = start >> 6, start & 63
        value = raw[first] >> offset
        if offset + bits > 64:
            value |= raw[first + 1] << (64 - offset)
        values.append(value & mask)
    return values


def _xyz(x, y, z):
    return {"x": x, "y": y, "z": z}


def root(template, name, author, description, time=0, data_version=None):
    """The root compound of a Litematica file for a template (nbt.Template)."""
    sx, sy, sz = template.size
    palette_index = {AIR: 0}
    palette = [{"Name": AIR[0]}]
    values = []
    tiles = []
    blocks = 0
    for y in range(sy):
        for z in range(sz):
            for x in range(sx):
                entry = template.blocks.get((x, y, z))
                key, data = entry if entry else (AIR, None)
                if key not in palette_index:
                    palette_index[key] = len(palette)
                    state = {"Name": key[0]}
                    if key[1]:
                        state["Properties"] = {k: str(v) for k, v in key[1]}
                    palette.append(state)
                values.append(palette_index[key])
                if key != AIR:
                    blocks += 1
                if data is not None:
                    tile = {"x": x, "y": y, "z": z}
                    tile.update(data)
                    tiles.append(tile)
    region = {
        "Position": _xyz(0, 0, 0),
        "Size": _xyz(sx, sy, sz),
        "BlockStatePalette": palette,
        "Entities": [],
        "TileEntities": tiles,
        "PendingBlockTicks": [],
        "PendingFluidTicks": [],
        "BlockStates": nbt.LongArray(pack(values, bits_for(len(palette)))),
    }
    metadata = {
        "Name": name,
        "Author": author,
        "Description": description,
        "RegionCount": 1,
        "TotalVolume": sx * sy * sz,
        "TotalBlocks": blocks,
        "TimeCreated": nbt.Long(time),
        "TimeModified": nbt.Long(time),
        "EnclosingSize": _xyz(sx, sy, sz),
    }
    return {
        "Version": VERSION,
        "SubVersion": SUB_VERSION,
        "MinecraftDataVersion": nbt.DATA_VERSION if data_version is None else data_version,
        "Metadata": metadata,
        "Regions": {name: region},
    }


def write(path, template, name, author, description, time=0, data_version=None):
    """Writes the Litematica file of a template. Returns True when the file is written (see nbt.write_nbt). With no
    data version, the file gets nbt.DATA_VERSION."""
    return nbt.write_nbt(path, root(template, name, author, description, time, data_version))


def read_any(path):
    """Returns (metadata, template, data version) of any Litematica file, as the Litematica reader of the world mod.

    - A region can have a negative size: then it goes from its position in the negative direction.
    - The template is the box around all the regions. The air blocks of the file are positions with no block.
    - The entities of the file do not go into the template.
    """
    data = nbt.decode_nbt(nbt.read_nbt_bytes(path))
    regions = []
    for name in sorted(data["Regions"]):
        region = data["Regions"][name]
        lows, lengths = [], []
        for axis in "xyz":
            pos, size = region["Position"][axis], region["Size"][axis]
            if size == 0:
                raise ValueError(f"The region {name} has a size of 0")
            lows.append(pos + size + 1 if size < 0 else pos)
            lengths.append(abs(size))
        regions.append((region, lows, lengths))
    low = [min(r[1][i] for r in regions) for i in range(3)]
    high = [max(r[1][i] + r[2][i] for r in regions) for i in range(3)]
    template = nbt.Template(*(high[i] - low[i] for i in range(3)))
    for region, (rx, ry, rz), (sx, sy, sz) in regions:
        palette = region["BlockStatePalette"]
        values = unpack(region["BlockStates"], sx * sy * sz, bits_for(len(palette)))
        tiles = {(t["x"], t["y"], t["z"]): {k: v for k, v in t.items() if k not in "xyz"}
                 for t in region.get("TileEntities", [])}
        i = 0
        for y in range(sy):
            for z in range(sz):
                for x in range(sx):
                    state = palette[values[i]]
                    i += 1
                    if state["Name"] not in ("minecraft:air", "minecraft:cave_air", "minecraft:void_air"):
                        template.set(rx - low[0] + x, ry - low[1] + y, rz - low[2] + z, state["Name"],
                                     state.get("Properties"), tiles.get((x, y, z)))
    return data.get("Metadata", {}), template, data["MinecraftDataVersion"]


def read(path):
    """Returns (metadata, template) of a Litematica file of the writer: one region at the position 0 0 0."""
    data = nbt.decode_nbt(nbt.read_nbt_bytes(path))
    (region,) = data["Regions"].values()
    size = region["Size"]
    sx, sy, sz = size["x"], size["y"], size["z"]
    palette = region["BlockStatePalette"]
    values = unpack(region["BlockStates"], sx * sy * sz, bits_for(len(palette)))
    tiles = {(t["x"], t["y"], t["z"]): {k: v for k, v in t.items() if k not in "xyz"} for t in region["TileEntities"]}
    template = nbt.Template(sx, sy, sz)
    i = 0
    for y in range(sy):
        for z in range(sz):
            for x in range(sx):
                state = palette[values[i]]
                i += 1
                if state["Name"] != AIR[0]:
                    template.set(x, y, z, state["Name"], state.get("Properties"), tiles.get((x, y, z)))
    return data["Metadata"], template
