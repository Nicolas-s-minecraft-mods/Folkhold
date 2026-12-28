package io.github.nicolasgoyon.folkhold.world.village;

import io.github.nicolasgoyon.folkhold.core.sim.economy.JobPosts;
import io.github.nicolasgoyon.folkhold.core.sim.economy.JobSkills;
import io.github.nicolasgoyon.folkhold.core.sim.schedule.DaySchedule;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.economy.Economies;
import io.github.nicolasgoyon.folkhold.world.network.VillageInfoPayload.Row;
import io.github.nicolasgoyon.folkhold.world.network.VillageInfoPayload.Section;
import io.github.nicolasgoyon.folkhold.world.settlement.LevelTables;
import io.github.nicolasgoyon.folkhold.world.village.schedule.VillageSchedule;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * The rows of the village heart screen for the life of the village: the market and the job posts.
 *
 * <ul>
 *   <li><b>market</b> (first rows of the economy section): the state of the market (see {@link VillageMarket.State}),
 *       or "not checked yet" before the first scan of the heart after a load, the market hours with the open or
 *       closed state at this time, and the days to the next market day with the extra offers of each worker on
 *       this day (no count when the config gives no extra offers).</li>
 *   <li><b>jobs</b> (a section): the number of active jobs, one row for each job post in the order of the posts (the
 *       job, the state of the post, the workers and the beds of its home), the number of homes with no post, the
 *       legacy job slots of a legacy village and their jobs, and a row when the last check of the growth found no
 *       place for a new home.</li>
 * </ul>
 * The server makes the rows when the player opens the screen. The client gets only these rows.
 */
public final class VillageLife {
    private static final String KEY = "screen.folkhold_world.village_heart.";
    /** Color of a bad value on wood. */
    private static final int TEXT_BAD = 0xE8846F;

    private VillageLife() {
    }

    /**
     * The market rows of a village: state, hours, market day.
     *
     * @param heart      the village heart
     * @param settlement the settlement of the village
     * @return the rows
     */
    public static List<Row> marketRows(VillageHeartBlockEntity heart, Settlement settlement) {
        List<Row> rows = new ArrayList<>();
        if (!(heart.getLevel() instanceof ServerLevel level)) {
            return rows;
        }
        boolean scanned = heart.getLayout().isScanned();
        VillageMarket.State state = scanned ? heart.marketState(level) : null;
        Component stateText = Component.translatable(marketStateKey(state));
        rows.add(new Row(Component.translatable(KEY + "market"), state != null && isBad(state)
                ? stateText.copy().withColor(TEXT_BAD) : stateText));
        DaySchedule schedule = VillageSchedule.schedule();
        rows.add(new Row(Component.translatable(KEY + "market_hours"),
                Component.translatable(marketHoursKey(VillageSchedule.isMarketOpen(level, settlement)),
                        DaySchedule.clock(VillageSchedule.marketStart(level, settlement)),
                        DaySchedule.clock(VillageSchedule.marketEnd(level, settlement)))));
        int days = VillageSchedule.daysToMarketDay(level, settlement);
        rows.add(new Row(Component.translatable(KEY + "market_day"),
                marketDayText(days, schedule.marketDayOffers())));
        return rows;
    }

    /**
     * The text of the market day: the days to the next market day, and the extra offers of each worker on this day.
     * With no extra offers, the text has no count.
     *
     * @param days   the days to the next market day, 0 on a market day
     * @param offers the extra offers of each worker on a market day
     * @return the text
     */
    static Component marketDayText(int days, int offers) {
        Component day = Component.translatable(marketDayKey(days), days);
        String key = marketDayOffersKey(offers);
        return key == null ? day : Component.translatable(key, day, offers);
    }

    /** The text of the extra offers of the market day: one offer, more offers, or null for no offer. */
    @Nullable
    static String marketDayOffersKey(int offers) {
        if (offers <= 0) {
            return null;
        }
        return KEY + (offers == 1 ? "market_day.offer" : "market_day.offers");
    }

    /**
     * The rows of the skill of the job posts, for the economy section of the heart screen (see
     * {@link io.github.nicolasgoyon.folkhold.core.sim.economy.JobSkills}). A heading, then one row for each post with
     * a job, in the order of the posts, and one row for each active job slot with no post. Each row gives the skill
     * level and the experience. Below Master, the value also gives the experience of the next level, and a bar shows
     * the progress in the level. With no post and no job slot, there are no rows.
     *
     * @param settlement the settlement
     * @return the rows
     */
    public static List<Row> skillRows(Settlement settlement) {
        List<Row> rows = new ArrayList<>();
        for (JobPosts.Post post : settlement.jobPosts().orElse(List.of())) {
            if (!post.jobId().isEmpty()) {
                rows.add(skillRow(jobName(post.jobId()), settlement.jobSkills().experience(post)));
            }
        }
        for (String jobId : new LinkedHashSet<>(Economies.activeSlots(settlement).slotJobs())) {
            rows.add(skillRow(Component.translatable(KEY + "skill.slot", jobName(jobId)),
                    settlement.jobSkills().slotExperience(jobId)));
        }
        if (!rows.isEmpty()) {
            rows.add(0, Row.heading(Component.translatable(KEY + "skills")));
        }
        return rows;
    }

    /** The row of the skill of one source: the level and the experience, with a bar below Master. */
    private static Row skillRow(Component label, int experience) {
        int level = JobSkills.level(experience);
        Component name = Component.translatable("merchant.level." + level);
        if (level >= JobSkills.MAX_LEVEL) {
            return new Row(label, Component.translatable(KEY + "skill_value.master", name, experience));
        }
        int start = JobSkills.threshold(level);
        int next = JobSkills.threshold(level + 1);
        return Row.bar(label, Component.translatable(KEY + "skill_value", name, experience, next),
                experience - start, next - start);
    }

    /**
     * The jobs section of a village.
     *
     * @param heart      the village heart
     * @param settlement the settlement of the village
     * @return the section
     */
    public static Section jobsSection(VillageHeartBlockEntity heart, Settlement settlement) {
        List<Row> rows = new ArrayList<>();
        MinecraftServer server = heart.getLevel() == null ? null : heart.getLevel().getServer();
        Optional<List<JobPosts.Post>> posts = settlement.jobPosts();
        int activeJobs = Economies.activeJobIds(settlement).size();
        List<String> legacyJobs = List.of();
        if (posts.isPresent()) {
            List<JobPosts.Post> list = posts.get();
            List<Integer> households = JobPosts.households(list,
                    job -> Economies.isValidJob(server, settlement, job), Economies.homeInhabitants(settlement));
            int activePosts = 0;
            for (int i = 0; i < list.size(); i++) {
                JobPosts.Post post = list.get(i);
                boolean valid = Economies.isValidJob(server, settlement, post.jobId());
                int workers = Collections.frequency(households, i);
                activePosts += valid && workers > 0 ? 1 : 0;
                Component value = Component.translatable(postStateKey(valid, workers), workers, post.homeBeds());
                rows.add(new Row(jobName(post.jobId()), valid && workers > 0 ? value
                        : value.copy().withColor(TEXT_BAD)));
            }
            heart.homes().ifPresent(homes -> rows.add(new Row(Component.translatable(KEY + "cottages"),
                    Component.literal(String.valueOf(homes.cottages())))));
            if (settlement.legacyJobs()) {
                List<String> slotJobs = settlement.economy().jobs();
                int slots = JobPosts.legacySlots(LevelTables.get().traits(settlement.level()).jobSlots(),
                        activePosts);
                legacyJobs = slotJobs.subList(0, Math.min(slotJobs.size(), slots));
            }
        }
        rows.add(0, new Row(Component.translatable(KEY + "active_jobs"), legacyJobs.isEmpty()
                ? Component.literal(String.valueOf(activeJobs))
                : Component.translatable(KEY + "active_jobs.legacy", activeJobs, legacyJobs.size())));
        if (!legacyJobs.isEmpty()) {
            rows.add(new Row(Component.translatable(KEY + "legacy_jobs"), Component.translatable(
                    KEY + "legacy_jobs.value", legacyJobs.size(),
                    ComponentUtils.formatList(legacyJobs, Component.literal(", "), VillageLife::jobName))));
        }
        if (heart.isHomeNoSpace()) {
            rows.add(new Row(Component.translatable(KEY + "new_home"),
                    Component.translatable(KEY + "new_home.no_space").withColor(TEXT_BAD)));
        }
        rows.addAll(skillRows(settlement));
        return new Section(Component.translatable(KEY + "jobs"), rows);
    }

    /**
     * The name of a job: the key {@code job.<namespace>.<path>}, with the path of the id as the fallback for a job of a
     * data pack with no name. A blank job sign (an empty job id) gives the text "No job".
     *
     * @param jobId the job id, for example {@code folkhold_world:farmer}, or an empty text
     * @return the name
     */
    public static Component jobName(String jobId) {
        if (jobId.isEmpty()) {
            return Component.translatable(KEY + "post.no_job");
        }
        return Component.translatableWithFallback(jobKey(jobId), jobId.substring(jobId.indexOf(':') + 1));
    }

    /** The translation key of the name of a job. */
    static String jobKey(String jobId) {
        return "job." + jobId.replace(':', '.');
    }

    /** The text of a market state, or of "not checked yet" for a null state (no scan after a load). */
    static String marketStateKey(@Nullable VillageMarket.State state) {
        return KEY + "market." + (state == null ? "unknown" : state.name().toLowerCase(Locale.ROOT));
    }

    /** True for a market state that the player can change: no free plot, or a block of a player. */
    static boolean isBad(VillageMarket.State state) {
        return state == VillageMarket.State.NO_SPACE || state == VillageMarket.State.BLOCKED;
    }

    /** The text of the market hours: open or closed at this time. */
    static String marketHoursKey(boolean open) {
        return KEY + (open ? "market_hours.open" : "market_hours.closed");
    }

    /** The text of the days to the next market day: today, tomorrow, or a number of days. */
    static String marketDayKey(int days) {
        if (days <= 0) {
            return KEY + "market_day.today";
        }
        return KEY + (days == 1 ? "market_day.tomorrow" : "market_day.days");
    }

    /** The text of the state of a post: job not valid, no inhabitant, or active. */
    static String postStateKey(boolean valid, int workers) {
        if (!valid) {
            return KEY + "post.not_valid";
        }
        return KEY + (workers > 0 ? "post.active" : "post.empty");
    }
}
