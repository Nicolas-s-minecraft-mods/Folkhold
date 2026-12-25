package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.notice.Notices;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** In-game tests for the notices. See {@link TestSupport}. */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class NoticeGameTests {

    private NoticeGameTests() {
    }

    /** The same warning shows at most once in the cooldown. Another kind of warning still shows. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "notice_cooldown")
    public static void warningsHaveACooldown(GameTestHelper helper) {
        ServerPlayer player = TestSupport.mockPlayer(helper);
        Component text = Component.literal("test");

        boolean first = Notices.warn(player, "test_kind", text, null);
        boolean second = Notices.warn(player, "test_kind", text, null);
        boolean other = Notices.warn(player, "test_other_kind", text, text);

        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.assertTrue(first, "The first warning must show");
        helper.assertTrue(!second, "The same warning must not show again in the cooldown");
        helper.assertTrue(other, "Another kind of warning must show");
        helper.succeed();
    }
}
