package io.github.nicolasgoyon.folkhold.world.registry;

import com.google.common.collect.ImmutableSet;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Villager professions of the world mod.
 *
 * <p>These professions have no job site block (see {@link io.github.nicolasgoyon.folkhold.world.village.VillageFolk}).
 * The other professions show the jobs of the economy that no vanilla profession shows (the {@code profession} of a
 * job file). The workers of the active jobs trade the goods of their jobs (see
 * {@link io.github.nicolasgoyon.folkhold.world.economy.Merchants}).
 */
public final class ModProfessions {
    private static final DeferredRegister<VillagerProfession> PROFESSIONS =
            DeferredRegister.create(Registries.VILLAGER_PROFESSION, FolkholdWorld.MOD_ID);

    /**
     * Merchant: no trades, no job site block. No villager gets this profession. The registry keeps it, so that a save
     * with a villager of this profession loads with no error. The heart gives this villager a profession of the
     * settlement (see {@link io.github.nicolasgoyon.folkhold.world.village.VillageFolk#assign}).
     */
    public static final DeferredHolder<VillagerProfession, VillagerProfession> MERCHANT = PROFESSIONS.register(
            "merchant", () -> profession("merchant", SoundEvents.VILLAGER_WORK_CARTOGRAPHER));

    /** Inhabitant of a faction village: no trades, no job site block. */
    public static final DeferredHolder<VillagerProfession, VillagerProfession> INHABITANT = PROFESSIONS.register(
            "inhabitant", () -> profession("inhabitant", null));

    /** Lumberjack, sawyer and carpenter: no trades, no job site block. */
    public static final DeferredHolder<VillagerProfession, VillagerProfession> LUMBERJACK = PROFESSIONS.register(
            "lumberjack", () -> profession("lumberjack", null));

    /** Baker and pastry cook: no trades, no job site block. */
    public static final DeferredHolder<VillagerProfession, VillagerProfession> BAKER = PROFESSIONS.register(
            "baker", () -> profession("baker", null));

    /** Miller: no trades, no job site block. */
    public static final DeferredHolder<VillagerProfession, VillagerProfession> MILLER = PROFESSIONS.register(
            "miller", () -> profession("miller", null));

    /** Herbalist: no trades, no job site block. */
    public static final DeferredHolder<VillagerProfession, VillagerProfession> HERBALIST = PROFESSIONS.register(
            "herbalist", () -> profession("herbalist", null));

    /**
     * Builder: does the constructions of the village. No trades, no job site block. The model of a builder is
     * animated (see {@link io.github.nicolasgoyon.folkhold.world.entity.AnimatedVillagers}).
     */
    public static final DeferredHolder<VillagerProfession, VillagerProfession> BUILDER = PROFESSIONS.register(
            "builder", () -> profession("builder", SoundEvents.VILLAGER_WORK_MASON));

    /**
     * Handyman: does the small work of the village. No trades, no job site block. The model of a handyman is
     * animated (see {@link io.github.nicolasgoyon.folkhold.world.entity.AnimatedVillagers}).
     */
    public static final DeferredHolder<VillagerProfession, VillagerProfession> HANDYMAN = PROFESSIONS.register(
            "handyman", () -> profession("handyman", SoundEvents.VILLAGER_WORK_TOOLSMITH));

    private ModProfessions() {
    }

    /**
     * A profession with no trades, no job site block and no requested items.
     *
     * @param name      the name of the profession, the last part of the translation key of its name
     * @param workSound the sound of the work, or null for none
     * @return the profession
     */
    private static VillagerProfession profession(String name, @Nullable SoundEvent workSound) {
        return new VillagerProfession(Component.translatable("entity.minecraft.villager." + FolkholdWorld.MOD_ID
                + "." + name), holder -> false, holder -> false, ImmutableSet.of(), ImmutableSet.of(), workSound,
                Int2ObjectMaps.emptyMap());
    }

    public static void register(IEventBus modEventBus) {
        PROFESSIONS.register(modEventBus);
    }
}
