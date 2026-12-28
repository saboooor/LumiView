package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Tadpole;
import org.bukkit.inventory.ItemStack;

/** Feeding removes ten percent of the remaining time, rounded down to whole seconds per portion. */
final class AnimalGrowth {
    private static final int FROG_AGE = 24_000;

    private AnimalGrowth() {}

    static Component tadpole(Tadpole tadpole, ItemStack slime) {
        if (tadpole.getAgeLock()) return Component.text("Tadpole · Age locked", NamedTextColor.GRAY);
        int age = tadpole.getAge();
        if (age < 0) return Component.text("Tadpole · Custom age", NamedTextColor.GRAY);
        if (age >= FROG_AGE) return Component.text("Tadpole · Growth due", NamedTextColor.GRAY);
        int remaining = FROG_AGE - age;
        String text = "Frog in " + ActivityLabels.duration(remaining);
        if (!ItemComponents.frogFood(slime)) return Component.text(text, NamedTextColor.GRAY);
        if (remaining < 200) return Component.text(text + " · Save your slime", NamedTextColor.GRAY);

        int amount = slime.getAmount();
        int used = 0;
        while (used < amount && remaining >= 200) {
            remaining -= remaining / 200 * 20;
            used++;
            if (used == 1) text += " · 1 → " + ActivityLabels.duration(remaining);
        }
        if (used > 1) text += " · " + used + " → " + ActivityLabels.duration(remaining);
        return Component.text(text, NamedTextColor.AQUA);
    }
}
