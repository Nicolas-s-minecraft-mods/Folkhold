package io.github.nicolasgoyon.folkhold.balance;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

/**
 * Entry point of the Folkhold Balance mod.
 *
 * <p>The mod has no function yet. It registers no item, entity, attachment or loot modifier. Coupled Carts reads the ids
 * {@code folkhold_balance:<path>} of a world as its own ids only when no mod registers them.
 */
@Mod(FolkholdBalance.MOD_ID)
public final class FolkholdBalance {
    public static final String MOD_ID = "folkhold_balance";
    public static final Logger LOGGER = LogUtils.getLogger();

    public FolkholdBalance(ModContainer modContainer) {
        LOGGER.info("{} {} loaded", MOD_ID, modContainer.getModInfo().getVersion());
    }
}
