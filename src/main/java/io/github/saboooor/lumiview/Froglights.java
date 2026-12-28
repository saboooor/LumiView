package io.github.saboooor.lumiview;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Frog;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.MagmaCube;
import org.bukkit.entity.Player;

/** Check the two halves of a froglight farm without targeting or moving prey for the frog. */
final class Froglights {
    private Froglights() {}

    static boolean tool(Material held) {
        return held == Material.MAGMA_CREAM || held == Material.OCHRE_FROGLIGHT
                || held == Material.VERDANT_FROGLIGHT || held == Material.PEARLESCENT_FROGLIGHT;
    }

    static void inspect(Player viewer, Material held) {
        var eye = viewer.getEyeLocation();
        var hit = Sightline.matchingEntity(viewer, eye, 6, entity -> entity instanceof Frog || entity instanceof MagmaCube);
        if (!(hit instanceof LivingEntity mob) || MobLabels.visiblePoint(viewer, mob, eye) == null) return;
        var food = Tag.ENTITY_TYPES_FROG_FOOD;
        if (food == null || !food.isTagged(EntityType.MAGMA_CUBE)) {
            viewer.sendActionBar(Component.text("Magma cubes are not frog food here", NamedTextColor.GRAY));
        } else if (mob instanceof MagmaCube cube) {
            viewer.sendActionBar(size(cube.getSize()));
        } else if (mob instanceof Frog frog) {
            viewer.sendActionBar(color(frog.getVariant().key(), held));
        }
    }

    static Component size(int size) {
        return size == 1 ? Component.text("Magma cube · Size 1 · Small enough for frogs", NamedTextColor.GREEN)
                : Component.text("Magma cube · Size " + size + " · Frogs need size 1", NamedTextColor.YELLOW);
    }

    static Component color(Key variant, Material held) {
        return switch (variant.asString()) {
            case "minecraft:temperate" -> compare("Temperate frog · Ochre froglight", Material.OCHRE_FROGLIGHT, held);
            case "minecraft:cold" -> compare("Cold frog · Verdant froglight", Material.VERDANT_FROGLIGHT, held);
            case "minecraft:warm" -> compare("Warm frog · Pearlescent froglight", Material.PEARLESCENT_FROGLIGHT, held);
            default -> Component.text("Custom frog · Unknown froglight", NamedTextColor.GRAY);
        };
    }

    private static Component compare(String name, Material drop, Material held) {
        if (held == Material.MAGMA_CREAM) return Component.text(name, NamedTextColor.AQUA);
        return held == drop ? Component.text(name + " · Match", NamedTextColor.GREEN)
                : Component.text(name + " · Different light", NamedTextColor.YELLOW);
    }
}
