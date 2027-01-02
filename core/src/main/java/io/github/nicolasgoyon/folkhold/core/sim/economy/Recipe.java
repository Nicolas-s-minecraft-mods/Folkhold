package io.github.nicolasgoyon.folkhold.core.sim.economy;

import java.util.List;
import java.util.Optional;

/**
 * What a job consumes and produces in one cycle.
 *
 * @param inputs  the items that the job consumes
 * @param outputs the items that the job produces
 */
public record Recipe(List<Input> inputs, List<Output> outputs) {

    /**
     * An item that the job consumes.
     *
     * @param item   the item id
     * @param count  the quantity (1 or more). The stock must contain this quantity.
     * @param chance the chance (0 to 1) that the job consumes each unit. A value below 1 is the wear of a tool:
     *               the job needs the tool, and uses it up sometimes.
     * @param better the item that the job takes in the place of this input when the stock contains it, or empty. It
     *               is not a need of the job: the caravans, the quests and the workers ask for {@code item} only.
     */
    public record Input(String item, int count, double chance, Optional<Better> better) {
        public Input {
            if (item == null || item.isBlank() || count < 1 || chance <= 0.0 || chance > 1.0) {
                throw new IllegalArgumentException("Invalid input: " + item + " x" + count + " " + chance);
            }
        }

        /** An input with no better item. */
        public Input(String item, int count, double chance) {
            this(item, count, chance, Optional.empty());
        }

        /** An input that the job always consumes. */
        public Input(String item, int count) {
            this(item, count, 1.0);
        }
    }

    /**
     * An item that a job takes first in the place of an input. Example: the baker takes flour first, and wheat when the
     * stock has no flour.
     *
     * @param item  the item id
     * @param count the quantity that takes the place of the input (1 or more)
     */
    public record Better(String item, int count) {
        public Better {
            if (item == null || item.isBlank() || count < 1) {
                throw new IllegalArgumentException("Invalid better item: " + item + " x" + count);
            }
        }
    }

    /**
     * An item that the job produces.
     *
     * @param item   the item id
     * @param count  the quantity (1 or more)
     * @param chance the chance (0 to 1) of each unit. The job produces each unit with this chance.
     */
    public record Output(String item, int count, double chance) {
        public Output {
            if (item == null || item.isBlank() || count < 1 || chance <= 0.0 || chance > 1.0) {
                throw new IllegalArgumentException("Invalid output: " + item + " x" + count + " " + chance);
            }
        }
    }

    public Recipe {
        inputs = List.copyOf(inputs);
        outputs = List.copyOf(outputs);
        if (outputs.isEmpty()) {
            throw new IllegalArgumentException("A recipe needs at least one output");
        }
    }
}
