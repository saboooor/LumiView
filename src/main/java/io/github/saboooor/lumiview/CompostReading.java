package io.github.saboooor.lumiview;

import java.util.NoSuchElementException;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.inventory.ItemStack;

/** Estimate a single fill from the offhand stack without running a compost event or rolling the world's RNG. */
final class CompostReading {
    private CompostReading() {}

    static Component inspect(Block block, ItemStack sample) {
        if (!(block.getBlockData() instanceof Levelled data)) return null;
        int level = data.getLevel(), full = data.getMaximumLevel() - 1;
        if (level > full) return ActivityLabels.composterText(level, full + 1);
        if (level == full) return Component.text("Compost settling · Bone meal soon", NamedTextColor.GOLD);
        int left = full - level;
        Component progress = Component.text("Compost · " + left + (left == 1 ? " layer left" : " layers left"),
                NamedTextColor.AQUA);
        if (!ItemComponents.compostSample(sample) || !sample.getType().isCompostable()) return progress;
        float chance;
        try {
            chance = sample.getType().getCompostChance();
        } catch (IllegalArgumentException | NoSuchElementException unavailable) {
            // A data pack can replace or remove the material's layer provider.
            return progress;
        }
        if (!(chance > 0 && chance <= 1)) return progress;
        return progress.appendNewline().append(odds(level, full, sample.getAmount(), chance));
    }

    static Component odds(int level, int full, int count, double chance) {
        // Vanilla's first piece always adds a layer, leaving the rest to independent rolls.
        int first = level == 0 ? 1 : 0;
        String next = first == 1 || chance == 1 ? "100%" : percent(chance);
        int rolls = count - first, needed = full - level - first;
        String stack = rolls < needed ? "0%" : needed == 0 || chance == 1 ? "100%"
                : percent(fillChance(rolls, needed, chance));
        return Component.text("Next layer · " + next, NamedTextColor.GREEN)
                .appendNewline().append(Component.text("Fill with " + count + " · " + stack, NamedTextColor.GOLD));
    }

    // Subtract the probabilities of 0 to needed-1 successes. At most six terms for a vanilla composter.
    private static double fillChance(int rolls, int needed, double chance) {
        double term = Math.pow(1 - chance, rolls), shortfall = term;
        for (int k = 1; k < needed; k++) {
            term *= (rolls - k + 1) * chance / (k * (1 - chance));
            shortfall += term;
        }
        return 1 - shortfall;
    }

    private static String percent(double chance) {
        long rounded = Math.round(100 * chance);
        return rounded <= 0 ? "<1%" : rounded >= 100 ? ">99%" : rounded + "%";
    }
}
