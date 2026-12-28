package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.block.data.type.DriedGhast;
import org.bukkit.entity.HappyGhast;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** One snowball gesture follows the dried block through rehydration and the ghastling through growth. */
final class GhastCare {
    private GhastCare() {}

    static void inspect(Player viewer, ItemStack snowballs) {
        if (ItemComponents.hidesName(snowballs)) return;
        var eye = viewer.getEyeLocation();
        var hit = Sightline.trace(viewer, eye, 6, HappyGhast.class);
        if (hit == null) return;
        if (hit.getHitEntity() instanceof HappyGhast ghast) {
            if (MobLabels.visiblePoint(viewer, ghast, eye) != null) {
                viewer.sendActionBar(AnimalGrowth.ghast(ghast, snowballs));
            }
            return;
        }
        var block = hit.getHitBlock();
        if (block != null && block.getType() == Material.DRIED_GHAST && block.getBlockData() instanceof DriedGhast dried) {
            viewer.sendActionBar(hydration(dried));
        }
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
