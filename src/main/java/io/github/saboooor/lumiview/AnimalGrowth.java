package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.AbstractCow;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Dolphin;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Goat;
import org.bukkit.entity.HappyGhast;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Rabbit;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.Squid;
import org.bukkit.entity.SulfurCube;
import org.bukkit.entity.Tadpole;
import org.bukkit.inventory.ItemStack;

/** Feeding removes ten percent of the remaining time, rounded down to whole seconds per portion. */
final class AnimalGrowth {
    private static final int GROWTH_TICKS = 24_000;

    private AnimalGrowth() {}

    // Some Bukkit Ageables (e.g. zombies) never grow up. Tadpoles use a separate, increasing timer.
    static boolean ageTarget(Entity mob) {
        return mob instanceof Animals || mob instanceof AbstractVillager || mob instanceof Dolphin
                || mob instanceof Squid || mob instanceof SulfurCube || mob instanceof Tadpole;
    }

    static Component dandelion(LivingEntity mob) {
        if (!ItemComponents.permitsAgeLock(mob.getType())) {
            return Component.text("Golden dandelion · Cannot lock this species", NamedTextColor.GRAY);
        }
        boolean locked;
        long remaining;
        if (mob instanceof Tadpole tadpole) {
            locked = tadpole.getAgeLock();
            remaining = (long) GROWTH_TICKS - tadpole.getAge();
        } else if (mob instanceof Ageable ageable) {
            if (ageable.isAdult()) return Component.text("Golden dandelion · Babies only", NamedTextColor.GRAY);
            locked = ageable.getAgeLock();
            remaining = -(long) ageable.getAge();
        } else return null;
        if (locked) return Component.text("Age locked · Unlocking restarts growth", NamedTextColor.AQUA);
        String time = remaining <= 0 ? "Growth due" : "Growing · " + ActivityLabels.duration(remaining);
        return Component.text(time + " · Locking resets progress", NamedTextColor.YELLOW);
    }

    static Component tadpole(Tadpole tadpole, ItemStack slime) {
        if (tadpole.getAgeLock()) return Component.text("Tadpole · Age locked", NamedTextColor.GRAY);
        int age = tadpole.getAge();
        if (age < 0) return Component.text("Tadpole · Custom age", NamedTextColor.GRAY);
        if (age >= GROWTH_TICKS) return Component.text("Tadpole · Growth due", NamedTextColor.GRAY);
        return forecast("Frog", GROWTH_TICKS - age, ItemComponents.frogFood(slime) ? slime.getAmount() : 0, "slime");
    }

    static Component farm(Animals animal, long portions) {
        // Other species can have custom growth rules or use the food to heal or tame instead.
        if (portions < 1 || !(animal instanceof AbstractCow || animal instanceof Chicken || animal instanceof Goat
                || animal instanceof Pig || animal instanceof Rabbit || animal instanceof Sheep
                || animal instanceof HappyGhast)) return null;
        int age = animal.getAge();
        if (age >= 0 || age < -GROWTH_TICKS || animal.getAgeLock()) return null;
        return forecast("Adult", -age, portions, "food");
    }

    static Component ghast(HappyGhast ghast, ItemStack snowballs) {
        int age = ghast.getAge();
        if (age >= 0) return Component.text("Happy ghast · Adult", NamedTextColor.GREEN);
        if (ghast.getAgeLock()) return Component.text("Ghastling · Age locked", NamedTextColor.GRAY);
        if (age < -GROWTH_TICKS) return Component.text("Ghastling · Custom age", NamedTextColor.GRAY);
        return forecast("Adult", -age, ghast.isBreedItem(snowballs) ? snowballs.getAmount() : 0, "snowballs");
    }

    static Component sulfur(SulfurCube cube, ItemStack slime) {
        if (cube.getFuseTicks() >= 0) return Component.text("Sulfur cube · Fuse lit", NamedTextColor.RED);
        int age = cube.getAge();
        if (age >= 0) return Component.text("Sulfur cube · Adult · Use an empty bucket", NamedTextColor.GREEN);
        if (cube.getAgeLock()) return Component.text("Sulfur cube · Age locked", NamedTextColor.GRAY);
        if (age < -GROWTH_TICKS) return Component.text("Sulfur cube · Custom age", NamedTextColor.GRAY);
        return forecast("Adult", -age, ItemComponents.sulfurFood(slime) ? slime.getAmount() : 0, "slime");
    }

    private static Component forecast(String stage, int remaining, long amount, String food) {
        String text = stage + " in " + ActivityLabels.duration(remaining);
        if (amount < 1) return Component.text(text, NamedTextColor.GRAY);
        if (remaining < 200) return Component.text(text + " · Save your " + food, NamedTextColor.GRAY);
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
