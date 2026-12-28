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
        return Healing.preview("One portion", health, maximum, gain, stack);
    }
}
