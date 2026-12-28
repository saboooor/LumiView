package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.block.data.type.DriedGhast;
import org.bukkit.entity.HappyGhast;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Check rehydration, growth and the visible riders on a happy ghast. */
final class GhastCare {
    private GhastCare() {}

    static boolean harness(Material type) {
        return type.name().endsWith("_HARNESS");
    }

    static void inspect(Player viewer, ItemStack sample) {
        boolean feeding = sample.getType() == Material.SNOWBALL;
        if (feeding ? ItemComponents.hidesName(sample) : !ItemComponents.harness(sample)) return;
        var eye = viewer.getEyeLocation();
        var hit = Sightline.trace(viewer, eye, 6, HappyGhast.class);
        if (hit == null) return;
        if (hit.getHitEntity() instanceof HappyGhast ghast) {
            if (MobLabels.visiblePoint(viewer, ghast, eye) != null) {
                var reading = feeding ? AnimalGrowth.ghast(ghast, sample) : flight(viewer, ghast, sample.getType());
                if (reading != null) viewer.sendActionBar(reading);
            }
            return;
        }
        var block = hit.getHitBlock();
        if (feeding && block != null && block.getType() == Material.DRIED_GHAST && block.getBlockData() instanceof DriedGhast dried) {
            viewer.sendActionBar(hydration(dried));
        }
    }

    static Component flight(Player viewer, HappyGhast ghast, Material sample) {
        if (!ghast.isAdult()) return Component.text("Ghastling · Wait until grown", NamedTextColor.YELLOW);
        var worn = ghast.getEquipment().getItem(EquipmentSlot.BODY);
        if (worn == null || worn.isEmpty()) return Component.text("Happy ghast · No harness", NamedTextColor.YELLOW);
        if (!ItemComponents.harness(worn)) return null;
        int riders = 0;
        for (var passenger : ghast.getPassengers()) {
            if (!passenger.isValid() || passenger != viewer && !Sightline.tracked(viewer, passenger)) continue;
            if (passenger instanceof Player player ? !Sightline.visiblePlayer(player) : passenger.isInvisible()) continue;
            riders++;
        }
        var type = worn.getType();
        var match = type == sample;
        return Component.translatable(type, NamedTextColor.WHITE)
                .append(Component.text(match ? " · Match" : " · Different", match ? NamedTextColor.GREEN : NamedTextColor.YELLOW))
                .append(Component.text(" · Visible riders " + riders + "/4", NamedTextColor.AQUA));
    }

    static Component hydration(DriedGhast dried) {
        int level = dried.getHydration();
        int max = dried.getMaximumHydration();
        String stage = "Hydration " + level + "/" + max;
        if (!dried.isWaterlogged()) {
            return Component.text(stage + (level == 0 ? " · Add water" : " · Drying · Add water"), NamedTextColor.YELLOW);
        }
        // The last level still needs a separate scheduled tick to spawn the ghastling.
        return level == max ? Component.text(stage + " · Ghastling next", NamedTextColor.GREEN)
                : Component.text(stage + " · " + (max - level + 1) + " steps to ghastling", NamedTextColor.AQUA);
    }
}
