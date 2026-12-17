package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.entity.VillageCat;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** TEMP CT: copies of catThatComesBackToItsAnchorDoesNotStopInTheGate with a trace. Removed before the merge. */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CtCatRepeatGameTests {
    private CtCatRepeatGameTests() {
    }

    private static void run(GameTestHelper helper, String tag) {
        VillageCatGameTests.buildGate(helper);
        VillageCat cat = VillageCatGameTests.cat(helper, VillageCatGameTests.START);
        cat.goalSelector.getAvailableGoals().removeIf(goal -> goal.getGoal() instanceof net.minecraft.world.entity.ai.goal.RandomStrollGoal);
        Vec3 anchor = Vec3.atBottomCenterOf(helper.absolutePos(VillageCatGameTests.ANCHOR));
        AABB gate = new AABB(helper.absolutePos(VillageCatGameTests.GATE)).expandTowards(0.0, 1.0, 0.0);
        CtDiag.trace(helper, cat, anchor, tag);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(cat.position().closerThan(anchor, 2.5)
                        && cat.getNavigation().isDone(), "The cat must walk back to its anchor: " + cat.position()))
                .thenExecute(() -> helper.assertFalse(cat.getBoundingBox().intersects(gate),
                        "The cat must not stop in the gate: " + cat.position()))
                .thenSucceed();
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_01")
    public static void ctCat01(GameTestHelper helper) {
        run(helper, "c01");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_02")
    public static void ctCat02(GameTestHelper helper) {
        run(helper, "c02");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_03")
    public static void ctCat03(GameTestHelper helper) {
        run(helper, "c03");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_04")
    public static void ctCat04(GameTestHelper helper) {
        run(helper, "c04");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_05")
    public static void ctCat05(GameTestHelper helper) {
        run(helper, "c05");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_06")
    public static void ctCat06(GameTestHelper helper) {
        run(helper, "c06");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_07")
    public static void ctCat07(GameTestHelper helper) {
        run(helper, "c07");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_08")
    public static void ctCat08(GameTestHelper helper) {
        run(helper, "c08");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_09")
    public static void ctCat09(GameTestHelper helper) {
        run(helper, "c09");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_10")
    public static void ctCat10(GameTestHelper helper) {
        run(helper, "c10");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_11")
    public static void ctCat11(GameTestHelper helper) {
        run(helper, "c11");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_12")
    public static void ctCat12(GameTestHelper helper) {
        run(helper, "c12");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_13")
    public static void ctCat13(GameTestHelper helper) {
        run(helper, "c13");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_14")
    public static void ctCat14(GameTestHelper helper) {
        run(helper, "c14");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_15")
    public static void ctCat15(GameTestHelper helper) {
        run(helper, "c15");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_16")
    public static void ctCat16(GameTestHelper helper) {
        run(helper, "c16");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_17")
    public static void ctCat17(GameTestHelper helper) {
        run(helper, "c17");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_18")
    public static void ctCat18(GameTestHelper helper) {
        run(helper, "c18");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_19")
    public static void ctCat19(GameTestHelper helper) {
        run(helper, "c19");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_20")
    public static void ctCat20(GameTestHelper helper) {
        run(helper, "c20");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_21")
    public static void ctCat21(GameTestHelper helper) {
        run(helper, "c21");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_22")
    public static void ctCat22(GameTestHelper helper) {
        run(helper, "c22");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_23")
    public static void ctCat23(GameTestHelper helper) {
        run(helper, "c23");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_24")
    public static void ctCat24(GameTestHelper helper) {
        run(helper, "c24");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_25")
    public static void ctCat25(GameTestHelper helper) {
        run(helper, "c25");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_26")
    public static void ctCat26(GameTestHelper helper) {
        run(helper, "c26");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_27")
    public static void ctCat27(GameTestHelper helper) {
        run(helper, "c27");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_28")
    public static void ctCat28(GameTestHelper helper) {
        run(helper, "c28");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_29")
    public static void ctCat29(GameTestHelper helper) {
        run(helper, "c29");
    }

    @GameTest(template = "arena", timeoutTicks = 300, batch = "ct_cat_30")
    public static void ctCat30(GameTestHelper helper) {
        run(helper, "c30");
    }
}
