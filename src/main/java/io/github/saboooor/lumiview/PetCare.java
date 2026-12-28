package io.github.saboooor.lumiview;

import io.papermc.paper.entity.CollarColorable;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Cat;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Wolf;
import org.bukkit.inventory.ItemStack;

/** Owner-only previews of feeding and collar colors without interacting with the pet. */
final class PetCare {
    private PetCare() {}

    static boolean ownedBy(Tameable pet, UUID viewer) {
        return pet.isTamed() && viewer.equals(pet.getOwnerUniqueId());
    }

    static Component preview(Tameable pet, UUID viewer, ItemStack item) {
        boolean wolf = pet instanceof Wolf;
        if (!(pet instanceof CollarColorable collar) || !wolf && !(pet instanceof Cat)
                || !ownedBy(pet, viewer) || item.isEmpty()) return null;
        // Cats try collar dye before food. Injured wolves feed first.
        boolean dye = ItemComponents.collarDye(item, wolf);
        if (dye && !wolf) return collar(collar, item);
        if (!pet.isBreedItem(item)) return dye ? collar(collar, item) : null;
        int nutrition = ItemComponents.petNutrition(item);
        if (nutrition <= 0) return null;
        var maximum = pet.getAttribute(Attribute.MAX_HEALTH);
        if (maximum == null) return null;
        // Paper exposes a double attribute, but the server caps health at its float value.
        double health = pet.getHealth();
        float limit = (float) maximum.getValue();
        if (dye && health >= limit) return collar(collar, item);
        return meal(health, limit, (wolf ? 2L : 1L) * nutrition, item.getAmount());
    }

    private static Component collar(CollarColorable pet, ItemStack item) {
        var proposed = ItemComponents.dyeColor(item);
        if (proposed == null) return null;
        var current = pet.getCollarColor();
        var text = Component.text("Collar · ", NamedTextColor.GOLD).append(DyeSwatches.DYE.of(current));
        if (proposed == current) return text.append(Component.text(" · Already wearing", NamedTextColor.GRAY));
        return text.append(Component.text(" → ")).append(DyeSwatches.DYE.of(proposed));
    }

    static Component meal(double health, double maximum, long gain, int stack) {
        float current = (float) health, limit = (float) maximum;
        if (!Float.isFinite(current) || !Float.isFinite(limit) || current <= 0 || limit <= 0
                || gain <= 0 || stack < 1) return null;
        if (current >= limit) return Component.text("Already at full health", NamedTextColor.GREEN);
        float after = Math.min(limit, current + gain);
        if (after == current) return null;
        long needed = portions(current, limit, gain);
        return Component.text("One portion · " + hearts(current) + " → " + hearts(after) + " ♥ · " + needed + " to full",
                stack >= needed ? NamedTextColor.GREEN : NamedTextColor.YELLOW);
    }

    private static long portions(float current, float limit, long gain) {
        // Fractional health rounds after each heal. Bound the replay at Paper's default health cap.
        int steps = 0;
        while (current < limit && current != (long) current && steps < 1024) {
            current += gain;
            steps++;
        }
        if (current >= limit) return steps;
        return (long) (steps + Math.ceil(((double) limit - current) / gain));
    }

    static double hearts(double points) {
        double tenths = (float) points * 5;
        return Math.round(tenths) / 10.0;
    }
}
