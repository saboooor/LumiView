package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Ask Paper about the angler's own bobber without reeling it in. */
final class FishingSpot implements SneakInspections.Tool {
    @Override
    public void inspect(Player angler, ItemStack held) {
        if (held.getType() != Material.FISHING_ROD) return;
        var hook = angler.getFishHook();
        if (hook == null || !hook.isValid() || hook.getState() != FishHook.HookState.BOBBING
                || hook.isInvisible() || !hook.isTrackedBy(angler) || !angler.canSee(hook)) return;
        var point = hook.getLocation();
        // Paper's query visits five blocks across, including neighboring chunks.
        if (angler.getWorld() != point.getWorld() || !Sightline.availableSquare(angler, point, 2)) return;
        boolean open = hook.isInOpenWater();
        var corner = point.toBlockLocation().add(-2, 0, -2);
        corner.setY(point.getY() + .2);
        BlockOutline.draw(angler, corner, 5, 0, 5, open ? Color.LIME : Color.ORANGE);
        angler.sendActionBar(open ? Component.text("Open water · Treasure possible", NamedTextColor.GREEN)
                : Component.text("Not open water · Check the 5×5 area", NamedTextColor.GOLD));
    }
}
