"""The material tiers of the schematics pack (see docs/research/schematics-pack.md, "Survival rules").

- `early`: wood, cobblestone, dirt, sand, glass, wool, and the blocks made from them.
- `mid`: also stone bricks, deepslate, terracotta, iron, copper, gold and the blocks made from them.
- `late`: also blocks from the Nether and the End.

Each block of a schematic must match a rule. A block with no rule stops the generators: add a rule for it.
"""
import re

TIERS = ("early", "mid", "late")

WOODS = ("oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "bamboo")
_WOOD = "|".join(WOODS)
_COLORS = ("white|orange|magenta|light_blue|yellow|lime|pink|gray|light_gray|cyan|purple|blue|brown|green|red"
           "|black")

# The rules, in order: the first rule that matches the block name (with no namespace) gives the tier.
RULES = (
    # Wood and the blocks made from wood.
    (rf"(stripped_)?({_WOOD})_(log|wood|planks|stairs|slab|fence|fence_gate|door|trapdoor|pressure_plate|button"
     rf"|sign|wall_sign|hanging_sign|wall_hanging_sign|leaves|sapling)", "early"),
    (r"bamboo_(block|mosaic|mosaic_stairs|mosaic_slab)|stripped_bamboo_block", "early"),
    (r"crafting_table|chest|barrel|composter|ladder|bookshelf|lectern|cartography_table|fletching_table"
     r"|smithing_table|loom|scaffolding|torch|wall_torch|campfire|note_block|jukebox", "early"),
    (rf"({_COLORS})_(bed|wool|carpet|banner|wall_banner)", "early"),
    # Stone that a wooden pickaxe gives, and the blocks made from it in a crafting table or a furnace.
    (r"(mossy_)?cobblestone(_stairs|_slab|_wall)?|stone(_stairs|_slab|_pressure_plate|_button)?|smooth_stone(_slab)?"
     r"|furnace|smoker|stonecutter|grindstone", "early"),
    # Earth, sand, glass and plants.
    (r"dirt|coarse_dirt|rooted_dirt|grass_block|farmland|dirt_path|podzol|mud|packed_mud|mud_bricks"
     r"(_stairs|_slab|_wall)?|clay|gravel|sand|red_sand|sandstone(_stairs|_slab|_wall)?|cut_sandstone(_slab)?"
     r"|smooth_sandstone(_stairs|_slab)?|glass|glass_pane", "early"),
    (rf"({_COLORS})_(stained_glass|stained_glass_pane)", "early"),
    (r"water|hay_block|wheat|carrots|potatoes|beetroots|pumpkin|carved_pumpkin|jack_o_lantern|melon|pumpkin_stem"
     r"|melon_stem|sugar_cane|short_grass|tall_grass|fern|large_fern|dandelion|poppy|cornflower|allium|azure_bluet"
     r"|oxeye_daisy|lily_of_the_valley|blue_orchid|(red|orange|white|pink)_tulip|flower_pot|potted_\w+|vine"
     r"|lily_pad|moss_block|moss_carpet|sweet_berry_bush|cactus|kelp|kelp_plant", "early"),
    # Stone bricks, deepslate, terracotta, bricks and the blocks of iron, copper and gold.
    (r"(mossy_|cracked_|chiseled_)?stone_bricks|(mossy_)?stone_brick(_stairs|_slab|_wall)", "mid"),
    (r"(cobbled_|polished_|chiseled_|cracked_)?deepslate(_bricks|_tiles)?(_stairs|_slab|_wall)?"
     r"|deepslate_(brick|tile)(_stairs|_slab|_wall)", "mid"),
    (r"(polished_)?(andesite|diorite|granite|tuff)(_stairs|_slab|_wall)?|calcite|dripstone_block", "mid"),
    (rf"(({_COLORS})_)?terracotta|({_COLORS})_glazed_terracotta|bricks|brick_(stairs|slab|wall)", "mid"),
    (r"lantern|soul_lantern|chain|iron_bars|iron_door|iron_trapdoor|cauldron|water_cauldron|hopper|anvil"
     r"|rail|powered_rail|detector_rail|activator_rail|lever|redstone_wire|redstone_torch|redstone_wall_torch"
     r"|redstone_lamp|blast_furnace|bell|chiseled_bookshelf|decorated_pot|soul_torch|soul_wall_torch", "mid"),
    (r"(exposed_|weathered_|oxidized_)?(waxed_)?(cut_)?copper(_block|_stairs|_slab|_door|_trapdoor|_grate|_bulb)?"
     r"|(waxed_)?(exposed_|weathered_|oxidized_)?(cut_copper|copper_block|chiseled_copper)(_stairs|_slab)?"
     r"|lightning_rod", "mid"),
    # The Nether and the End.
    (r"\w*(nether|blackstone|basalt|quartz|crimson|warped|glowstone|shroomlight|purpur|end_stone|end_rod"
     r"|soul_sand|soul_soil|magma)\w*", "late"),
)

_COMPILED = tuple((re.compile(pattern), tier) for pattern, tier in RULES)


def tier_of(name):
    """The tier of a block (for example "minecraft:oak_planks"), or None when no rule matches."""
    plain = name.split(":", 1)[1] if ":" in name else name
    for pattern, tier in _COMPILED:
        if pattern.fullmatch(plain):
            return tier
    return None


def too_high(template, tier):
    """The blocks of a template with a tier higher than tier, and the blocks with no rule, as sorted texts."""
    limit = TIERS.index(tier)
    problems = set()
    for (key, _) in template.blocks.values():
        name = key[0]
        found = tier_of(name)
        if found is None:
            problems.add(f"{name}: no tier rule")
        elif TIERS.index(found) > limit:
            problems.add(f"{name}: tier {found}")
    return sorted(problems)
