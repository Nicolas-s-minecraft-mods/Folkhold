package io.github.nicolasgoyon.folkhold.world.client;

import io.github.nicolasgoyon.folkhold.world.network.WorkshopEntry;
import java.util.Locale;
import java.util.Optional;
import javax.annotation.Nullable;

/**
 * The filters of the building workshop. Each filter is optional, and the filters add up.
 *
 * @param culture the village style, or null for all
 * @param type    the building type, or null for all
 * @param job     the job id, or null for all
 * @param tier    the tier, or 0 for all
 * @param state   the state of the plots
 */
record WorkshopFilters(@Nullable String culture, @Nullable String type, @Nullable String job, int tier,
        State state) {
    /** No filter. */
    static final WorkshopFilters NONE = new WorkshopFilters(null, null, null, 0, State.ALL);

    /** A filter on the state of the plots. */
    enum State {
        ALL, CHANGED, NEW, WARNINGS;

        boolean accepts(WorkshopEntry entry) {
            return switch (this) {
                case ALL -> true;
                case CHANGED -> entry.changed();
                case NEW -> entry.created();
                case WARNINGS -> !entry.warnings().isEmpty();
            };
        }
    }

    /**
     * True if a plot matches the filters and a text.
     *
     * @param entry the plot
     * @param names the texts of the plot that the player can search: its name, its type, its job and its cultures
     * @param text  the words that the player types. Each word must be in the names.
     */
    boolean accepts(WorkshopEntry entry, String names, String text) {
        if ((culture != null && !entry.definition().styles().contains(culture)
                && !entry.definition().cultureStyle().equals(Optional.of(culture)))
                || (type != null && !entry.definition().type().equals(type))
                || (job != null && !entry.definition().job().equals(Optional.of(job)))
                || (tier != 0 && entry.definition().tier() != tier) || !state.accepts(entry)) {
            return false;
        }
        String all = names.toLowerCase(Locale.ROOT);
        for (String word : text.trim().toLowerCase(Locale.ROOT).split("\\s+", -1)) {
            if (!all.contains(word)) {
                return false;
            }
        }
        return true;
    }

    WorkshopFilters withCulture(@Nullable String value) {
        return new WorkshopFilters(value, type, job, tier, state);
    }

    WorkshopFilters withType(@Nullable String value) {
        return new WorkshopFilters(culture, value, job, tier, state);
    }

    WorkshopFilters withJob(@Nullable String value) {
        return new WorkshopFilters(culture, type, value, tier, state);
    }

    WorkshopFilters withTier(int value) {
        return new WorkshopFilters(culture, type, job, value, state);
    }

    WorkshopFilters withState(State value) {
        return new WorkshopFilters(culture, type, job, tier, value);
    }
}
