package io.github.saboooor.lumiview;

import io.papermc.paper.entity.Shearable;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Bogged;
import org.bukkit.entity.CopperGolem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.MushroomCow;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.Snowman;
import org.bukkit.entity.SulfurCube;
import org.bukkit.inventory.ItemStack;

/** Shears can point at a mob or a hive. Resolve only the first visible target. */
record HarvestInspection(boolean animals, boolean hives) implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack held) {
        Material tool = held.getType();
        boolean mobs = animals && tool == Material.SHEARS;
        boolean hive = hives && (tool == Material.SHEARS || tool == Material.GLASS_BOTTLE);
        if (!mobs && !hive) return;
        var eye = player.getEyeLocation();
        var hit = mobs ? Sightline.trace(player, eye, 6, Shearable.class) : Sightline.block(player, eye, 6);
        if (hit == null) return;
        if (hit.getHitEntity() instanceof Shearable target && target instanceof LivingEntity living) {
            if (MobLabels.visiblePoint(player, living, eye) != null) player.sendActionBar(reading(target));
        } else if (hive && hit.getHitBlock() != null) {
            HiveReading.inspect(player, hit.getHitBlock());
        }
    }

    static Component reading(Shearable target) {
        // A sulfur cube checks age and fuse before it consults the equipped-block flag.
        if (target instanceof SulfurCube cube) {
            if (cube.getFuseTicks() >= 0) return Component.text("Sulfur cube · Fuse lit", NamedTextColor.RED);
            if (!cube.isAdult()) return Component.text("Sulfur cube · Too young to shear", NamedTextColor.GRAY);
        }
        boolean ready = target.readyToBeSheared();
        if (target instanceof Sheep sheep && ready) {
            var color = sheep.getColor();
            var text = Component.text("Ready to shear", NamedTextColor.GREEN);
            return color == null ? text : text.appendSpace().append(DyeSwatches.WOOL.of(color));
        }
        if (target instanceof MushroomCow cow && ready) {
            String prefix = cow.hasEffectsForNextStew() ? "Collect stew first" : "Mooshroom";
            return Component.text(prefix + " · Shearing turns it into a cow", NamedTextColor.GOLD);
        }
        String line = switch (target) {
            case Sheep sheep -> sheep.isAdult() ? "Sheep · Waiting for wool" : "Lamb · Too young to shear";
            case MushroomCow cow -> "Mooshroom · Not ready to shear";
            case Snowman golem -> ready ? "Snow golem · Remove pumpkin" : "Snow golem · No pumpkin";
            case Bogged skeleton -> ready ? "Bogged · Mushrooms ready" : "Bogged · Already sheared";
            case CopperGolem golem -> ready ? "Copper golem · Shear antenna item" : "Copper golem · Nothing to shear";
            case SulfurCube cube -> ready ? "Sulfur cube · Shear out block" : "Sulfur cube · Nothing to shear";
            default -> ready ? "Ready to shear" : "Not ready to shear";
        };
        return Component.text(line, ready ? NamedTextColor.GREEN : NamedTextColor.GRAY);
    }
}
