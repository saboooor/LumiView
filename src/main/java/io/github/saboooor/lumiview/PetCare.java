package io.github.saboooor.lumiview;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Cat;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Wolf;
import org.bukkit.inventory.ItemStack;

/** A private preview of one feeding, before any changes made by other plugins. */
final class PetCare {
    private PetCare() {}

    static boolean ownedBy(Tameable pet, UUID viewer) {
        return pet.isTamed() && viewer.equals(pet.getOwnerUniqueId());
    }

    static Component preview(Tameable pet, UUID viewer, ItemStack item) {
        boolean wolf = pet instanceof Wolf;
        if (!wolf && !(pet instanceof Cat) || !ownedBy(pet, viewer) || item.isEmpty()) return null;
        // Cats try collar dye before food. Injured wolves feed first.
        if (!pet.isBreedItem(item) || !wolf && ItemComponents.catDye(item)) return null;
        int nutrition = ItemComponents.petNutrition(item);
        if (nutrition <= 0) return null;
        var maximum = pet.getAttribute(Attribute.MAX_HEALTH);
        return maximum == null ? null : meal(pet.getHealth(), maximum.getValue(),
                (wolf ? 2L : 1L) * nutrition, item.getAmount());
    }

    static Component meal(double health, double maximum, long gain, int stack) {
        if (!Double.isFinite(health) || !Double.isFinite(maximum) || health <= 0 || maximum <= 0
                || gain <= 0 || stack < 1) return null;
        if (health >= maximum) return Component.text("Already at full health", NamedTextColor.GREEN);
        double after = Math.min(maximum, health + gain);
        long needed = (long) Math.ceil((maximum - health) / gain);
        return Component.text("One portion · " + hearts(health) + " → " + hearts(after) + " ♥ · " + needed + " to full",
                stack >= needed ? NamedTextColor.GREEN : NamedTextColor.YELLOW);
    }

    static double hearts(double points) {
        return Math.round(points * 5) / 10.0;
    }
}
