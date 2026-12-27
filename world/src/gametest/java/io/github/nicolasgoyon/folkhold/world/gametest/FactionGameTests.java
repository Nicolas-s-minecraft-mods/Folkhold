package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.faction.Attitude;
import io.github.nicolasgoyon.folkhold.core.sim.faction.CultureRegions;
import io.github.nicolasgoyon.folkhold.core.sim.faction.FactionSpec;
import io.github.nicolasgoyon.folkhold.core.sim.faction.FactionTrait;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.entity.CaptainEntity;
import io.github.nicolasgoyon.folkhold.world.entity.FactionGolemEntity;
import io.github.nicolasgoyon.folkhold.world.entity.FactionUnit;
import io.github.nicolasgoyon.folkhold.world.entity.RiderEntity;
import io.github.nicolasgoyon.folkhold.world.faction.CultureMap;
import io.github.nicolasgoyon.folkhold.world.faction.Cultures;
import io.github.nicolasgoyon.folkhold.world.faction.FactionData;
import io.github.nicolasgoyon.folkhold.world.village.GarrisonRole;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.block.entity.BannerPatternLayers;

/**
 * In-game tests for the factions. See {@link TestSupport} for the templates and the helpers.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class FactionGameTests {
    private static final BlockPos HEART = new BlockPos(8, 1, 8);
    /** The first level of the tier {@code city}: its garrison has each role. */
    private static final int CITY_LEVEL = 13;

    private FactionGameTests() {
    }

    /** The world has 5 to 7 factions with known cultures and start relations. */
    @GameTest(template = "empty", batch = "faction_data")
    public static void worldHasFactions(GameTestHelper helper) {
        FactionData data = FactionData.get(helper.getLevel().getServer());
        List<FactionSpec> factions = data.factions();
        helper.assertTrue(factions.size() >= 5 && factions.size() <= 7,
                "Expected 5 to 7 factions, found " + factions.size());
        helper.assertTrue(factions.stream().allMatch(f -> Cultures.byId(f.cultureId()).isPresent()),
                "Each faction must have a known culture");
        helper.assertTrue(!data.relations().asMap().isEmpty(), "The factions must have start relations");
        helper.succeed();
    }

    /** The faction data loads with an unknown trait name (skipped) and an unknown attitude name (neutral). */
    @GameTest(template = "empty", batch = "faction_data_lenient")
    public static void unknownNamesDoNotStopTheLoad(GameTestHelper helper) {
        CompoundTag entry = new CompoundTag();
        entry.putString("Id", "test_faction_284");
        entry.putString("Culture", "test_culture");
        entry.putString("Name", "Lenienthold");
        entry.putInt("Color", 0x123456);
        entry.putString("Attitude", "no_such_attitude");
        ListTag traits = new ListTag();
        traits.add(StringTag.valueOf("no_such_trait"));
        traits.add(StringTag.valueOf(FactionTrait.MERCHANT.name().toLowerCase(Locale.ROOT)));
        entry.put("Traits", traits);
        ListTag factions = new ListTag();
        factions.add(entry);
        CompoundTag tag = new CompoundTag();
        tag.put("Factions", factions);

        FactionData data = FactionData.load(tag, helper.getLevel().registryAccess());

        FactionSpec faction = data.byId("test_faction_284").orElse(null);
        helper.assertTrue(faction != null, "The faction must load");
        helper.assertTrue(faction.attitude() == Attitude.NEUTRAL, "An unknown attitude gives neutral");
        helper.assertTrue(faction.traits().equals(Set.of(FactionTrait.MERCHANT)),
                "The known trait stays and the unknown trait is skipped: " + faction.traits());
        helper.succeed();
    }

    /**
     * A position belongs to a faction of the culture of its region. The culture of a region is the same for all the
     * positions of the region, and it is a culture of the mod.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "faction_regions")
    public static void ownerHasTheCultureOfTheRegion(GameTestHelper helper) {
        FactionData data = FactionData.get(helper.getLevel().getServer());
        CultureMap map = CultureMap.of(helper.getLevel());
        BlockPos pos = helper.absolutePos(BlockPos.ZERO);
        int start = CultureRegions.region(pos.getX()) * CultureRegions.REGION;
        String culture = map.cultureAt(pos.getX(), pos.getZ());
        boolean sameRegion = culture.equals(map.cultureAt(start, pos.getZ()))
                && culture.equals(map.cultureAt(start + CultureRegions.REGION - 1, pos.getZ()));
        boolean known = Cultures.byId(culture).isPresent();
        String owner = data.ownerAt(pos).cultureId();

        helper.assertTrue(known, "The culture of a region must be a culture of the mod: " + culture);
        helper.assertTrue(sameRegion, "All the positions of a region must have the same culture");
        helper.assertTrue(owner.equals(culture),
                "The owner must have the culture of the region: " + owner + ", not " + culture);
        helper.succeed();
    }

    /** A village belongs to the faction of its territory, and its garrison has the same faction. */
    @GameTest(template = "arena", batch = "faction_village")
    public static void villageAndGarrisonGetTheTerritoryFaction(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        helper.setBlock(HEART, ModBlocks.VILLAGE_HEART.get());
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) helper.getLevel()
                .getBlockEntity(helper.absolutePos(HEART));
        heart.ensureGarrison(helper.getLevel().getGameTime());
        String expected = FactionData.get(helper.getLevel().getServer()).ownerAt(helper.absolutePos(HEART)).id();
        String actual = heart.getFactionId();
        List<FactionUnit> units = heart.getUnits();
        boolean unitsMatch = !units.isEmpty() && units.stream().allMatch(unit -> expected.equals(unit.getFactionId()));
        units.forEach(Entity::discard);

        helper.assertTrue(expected.equals(actual), "The village faction must be " + expected + ", not " + actual);
        helper.assertTrue(unitsMatch, "All units must have the faction of the village");
        helper.succeed();
    }

    /**
     * Units wear the color of their faction: a tabard, or an armband for a golem. The captain wears the banner of its
     * faction. The village is a city: its garrison has each role.
     */
    @GameTest(template = "arena", batch = "faction_visuals")
    public static void unitsWearFactionColors(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        helper.setBlock(HEART, ModBlocks.VILLAGE_HEART.get());
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) helper.getLevel()
                .getBlockEntity(helper.absolutePos(HEART));
        TestSupport.setLevel(helper, heart, CITY_LEVEL);
        heart.ensureGarrison(helper.getLevel().getGameTime());
        FactionSpec faction = FactionData.get(helper.getLevel().getServer()).byId(heart.getFactionId()).orElseThrow();
        List<FactionUnit> units = heart.getUnits();
        Set<GarrisonRole> roles = units.stream().map(FactionUnit::role)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(GarrisonRole.class)));
        boolean tabards = units.stream()
                .filter(unit -> !(unit instanceof CaptainEntity) && !(unit instanceof FactionGolemEntity))
                .allMatch(unit -> {
                    DyedItemColor color = unit.getItemBySlot(EquipmentSlot.CHEST).get(DataComponents.DYED_COLOR);
                    return color != null && color.rgb() == faction.color();
                });
        boolean armbands = units.stream()
                .filter(FactionGolemEntity.class::isInstance)
                .map(FactionGolemEntity.class::cast)
                .allMatch(golem -> golem.getArmbandColor() == faction.color());
        boolean banner = units.stream()
                .filter(CaptainEntity.class::isInstance)
                .allMatch(unit -> {
                    BannerPatternLayers layers = unit.getItemBySlot(EquipmentSlot.HEAD)
                            .get(DataComponents.BANNER_PATTERNS);
                    return layers != null && !layers.layers().isEmpty();
                });
        units.forEach(unit -> {
            if (unit instanceof RiderEntity rider && rider.getHorse() != null) {
                rider.getHorse().discard();
            }
            unit.discard();
        });

        helper.assertTrue(roles.equals(EnumSet.allOf(GarrisonRole.class)),
                "The garrison of a city must have each role, found " + roles);
        helper.assertTrue(tabards, "Each unit must wear a tabard in the color of its faction");
        helper.assertTrue(armbands, "Each golem must wear an armband in the color of its faction");
        helper.assertTrue(banner, "The captain must wear the banner of its faction");
        helper.succeed();
    }
}
