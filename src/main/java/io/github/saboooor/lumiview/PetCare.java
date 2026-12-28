package io.github.saboooor.lumiview;

import io.papermc.paper.entity.CollarColorable;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.AbstractNautilus;
import org.bukkit.entity.Cat;
import org.bukkit.entity.Parrot;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Wolf;
import org.bukkit.inventory.ItemStack;

/** Estimate taming attempts for wild animals. Meals and collar previews are owner-only. */
final class PetCare {
    private PetCare() {}

    static boolean ownedBy(Tameable pet, UUID viewer) {
        return pet.isTamed() && viewer.equals(pet.getOwnerUniqueId());
    }

    static Component offering(Tameable pet, UUID viewer, ItemStack item) {
        var hint = pet.isTamed() ? preview(pet, viewer, item) : wild(pet, item);
        // A wild parrot tries its taming food first if a data pack puts an item in both tags.
        if (hint == null && pet instanceof Parrot && ItemComponents.parrotPoison(item)) {
            return Component.text("Poisonous to parrots · Do not feed", NamedTextColor.RED);
        }
        return hint;
    }

    static Component wild(Tameable pet, ItemStack item) {
        return switch (pet) {
            case Wolf wolf when item.getType() == Material.BONE && NoteItems.visible(item) -> wolf.isAngry()
                    ? Component.text("Wolf · Wait until calm", NamedTextColor.YELLOW) : taming(3, item.getAmount());
            case Cat cat when ItemComponents.catTreat(item) -> taming(3, item.getAmount());
            case AbstractNautilus mount when mount.isAdult() && ItemComponents.nautilusTreat(item) -> taming(3, item.getAmount());
            // A parrot's taming seeds are separate from its breeding food check.
            case Parrot parrot when ItemComponents.parrotTreat(item) -> taming(10, item.getAmount());
            default -> null;
        };
    }

    private static Component taming(int odds, int count) {
        if (count < 1) return null;
        var text = Component.text("Taming · 1 in " + odds + " per try", NamedTextColor.AQUA);
        if (count == 1) return text;
        double percent = 100 * (1 - Math.pow(1 - 1.0 / odds, count));
        String chance = percent > 99 ? ">99%" : "≈" + Math.round(percent) + "%";
        return text.append(Component.text(" · " + chance + " in " + count + " tries", NamedTextColor.GREEN));
    }

    static Component preview(Tameable pet, UUID viewer, ItemStack item) {
        if (pet instanceof AbstractNautilus nautilus) {
            // Babies use the growth interaction. Even fish buckets carry nutrition for adult mounts.
            if (!ownedBy(pet, viewer) || !nautilus.isAdult() || item.isEmpty() || !pet.isBreedItem(item)) return null;
            return feeding(pet, item, ItemComponents.nautilusHealing(item), null);
        }
        boolean wolf = pet instanceof Wolf;
        if (!(pet instanceof CollarColorable collar) || !wolf && !(pet instanceof Cat)
                || !ownedBy(pet, viewer) || item.isEmpty()) return null;
        // Cats try collar dye before food. Injured wolves feed first.
        boolean dye = ItemComponents.collarDye(item, wolf);
        if (dye && !wolf) return collar(collar, item);
        if (!pet.isBreedItem(item)) return dye ? collar(collar, item) : null;
        return feeding(pet, item, (wolf ? 2L : 1L) * ItemComponents.petNutrition(item), dye ? collar : null);
    }

    private static Component feeding(Tameable pet, ItemStack item, long gain, CollarColorable dyeTarget) {
        if (gain <= 0) return null;
        var maximum = pet.getAttribute(Attribute.MAX_HEALTH);
        if (maximum == null) return null;
        // Paper exposes a double attribute, but the server caps health at its float value.
        double health = pet.getHealth();
        float limit = (float) maximum.getValue();
        if (dyeTarget != null && health >= limit) return collar(dyeTarget, item);
        return meal(health, limit, gain, item.getAmount());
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
