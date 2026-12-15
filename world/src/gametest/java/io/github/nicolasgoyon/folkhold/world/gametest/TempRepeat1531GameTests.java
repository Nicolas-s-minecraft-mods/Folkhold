package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Temporary copies of the GameTests of issue #1531, to check their stability. */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TempRepeat1531GameTests {
    private TempRepeat1531GameTests() {
    }

    /** Copy 1. */
    @GameTest(template = "arena", timeoutTicks = 1600, batch = "temp_1531_eave")
    public static void eaveJumpCopy01(GameTestHelper helper) {
        HighGroundGameTests.villagerInAJumpOnAnEaveKeepsItsBed(helper);
    }

    /** Copy 2. */
    @GameTest(template = "arena", timeoutTicks = 1600, batch = "temp_1531_eave")
    public static void eaveJumpCopy02(GameTestHelper helper) {
        HighGroundGameTests.villagerInAJumpOnAnEaveKeepsItsBed(helper);
    }

    /** Copy 3. */
    @GameTest(template = "arena", timeoutTicks = 1600, batch = "temp_1531_eave")
    public static void eaveJumpCopy03(GameTestHelper helper) {
        HighGroundGameTests.villagerInAJumpOnAnEaveKeepsItsBed(helper);
    }

    /** Copy 4. */
    @GameTest(template = "arena", timeoutTicks = 1600, batch = "temp_1531_eave")
    public static void eaveJumpCopy04(GameTestHelper helper) {
        HighGroundGameTests.villagerInAJumpOnAnEaveKeepsItsBed(helper);
    }

    /** Copy 5. */
    @GameTest(template = "arena", timeoutTicks = 1600, batch = "temp_1531_eave")
    public static void eaveJumpCopy05(GameTestHelper helper) {
        HighGroundGameTests.villagerInAJumpOnAnEaveKeepsItsBed(helper);
    }

    /** Copy 6. */
    @GameTest(template = "arena", timeoutTicks = 1600, batch = "temp_1531_eave")
    public static void eaveJumpCopy06(GameTestHelper helper) {
        HighGroundGameTests.villagerInAJumpOnAnEaveKeepsItsBed(helper);
    }

    /** Copy 7. */
    @GameTest(template = "arena", timeoutTicks = 1600, batch = "temp_1531_eave")
    public static void eaveJumpCopy07(GameTestHelper helper) {
        HighGroundGameTests.villagerInAJumpOnAnEaveKeepsItsBed(helper);
    }

    /** Copy 8. */
    @GameTest(template = "arena", timeoutTicks = 1600, batch = "temp_1531_eave")
    public static void eaveJumpCopy08(GameTestHelper helper) {
        HighGroundGameTests.villagerInAJumpOnAnEaveKeepsItsBed(helper);
    }

    /** Copy 9. */
    @GameTest(template = "arena", timeoutTicks = 1600, batch = "temp_1531_eave")
    public static void eaveJumpCopy09(GameTestHelper helper) {
        HighGroundGameTests.villagerInAJumpOnAnEaveKeepsItsBed(helper);
    }

    /** Copy 10. */
    @GameTest(template = "arena", timeoutTicks = 1600, batch = "temp_1531_eave")
    public static void eaveJumpCopy10(GameTestHelper helper) {
        HighGroundGameTests.villagerInAJumpOnAnEaveKeepsItsBed(helper);
    }

    /** Copy 11. */
    @GameTest(template = "arena", timeoutTicks = 1600, batch = "temp_1531_eave")
    public static void eaveJumpCopy11(GameTestHelper helper) {
        HighGroundGameTests.villagerInAJumpOnAnEaveKeepsItsBed(helper);
    }

    /** Copy 12. */
    @GameTest(template = "arena", timeoutTicks = 1600, batch = "temp_1531_eave")
    public static void eaveJumpCopy12(GameTestHelper helper) {
        HighGroundGameTests.villagerInAJumpOnAnEaveKeepsItsBed(helper);
    }

    /** Copy 1. */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "temp_1531_search")
    public static void searchCopy01(GameTestHelper helper) {
        VillagerSleepGameTests.searchThatCannotStartIsNotAFailedSearch(helper);
    }

    /** Copy 2. */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "temp_1531_search")
    public static void searchCopy02(GameTestHelper helper) {
        VillagerSleepGameTests.searchThatCannotStartIsNotAFailedSearch(helper);
    }

    /** Copy 3. */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "temp_1531_search")
    public static void searchCopy03(GameTestHelper helper) {
        VillagerSleepGameTests.searchThatCannotStartIsNotAFailedSearch(helper);
    }

    /** Copy 4. */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "temp_1531_search")
    public static void searchCopy04(GameTestHelper helper) {
        VillagerSleepGameTests.searchThatCannotStartIsNotAFailedSearch(helper);
    }

    /** Copy 5. */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "temp_1531_search")
    public static void searchCopy05(GameTestHelper helper) {
        VillagerSleepGameTests.searchThatCannotStartIsNotAFailedSearch(helper);
    }

    /** Copy 6. */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "temp_1531_search")
    public static void searchCopy06(GameTestHelper helper) {
        VillagerSleepGameTests.searchThatCannotStartIsNotAFailedSearch(helper);
    }
}
