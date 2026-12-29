package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Ask Paper about the angler's own bobber without reeling it in. */
record FishingSpot(boolean clockEnabled) implements SneakInspections.Tool {
    @Override
    public void inspect(Player angler, ItemStack held) {
        if (held.getType() != Material.FISHING_ROD) return;
        var hook = angler.getFishHook();
        if (hook == null || !hook.isValid() || hook.getState() != FishHook.HookState.BOBBING
                || hook.isInvisible() || !hook.isTrackedBy(angler) || !angler.canSee(hook)) return;
        var point = hook.getLocation();
        if (angler.getWorld() != point.getWorld()) return;
        if (clockEnabled) {
            var off = angler.getInventory().getItemInOffHand();
            if (off.getType() == Material.CLOCK) {
                if (NoteItems.visible(held) && NoteItems.visible(off)
                        && Sightline.available(point.getWorld(), angler, point.getBlockX() >> 4, point.getBlockZ() >> 4)) {
                    angler.sendActionBar(timing(hook, point));
                }
                return;
            }
        }
        // Paper's open-water query visits five blocks across, including neighboring chunks.
        if (!Sightline.availableSquare(angler, point, 2)) return;
        boolean open = hook.isInOpenWater();
        var corner = point.toBlockLocation().add(-2, 0, -2);
        corner.setY(point.getY() + .2);
        BlockOutline.draw(angler, corner, 5, 0, 5, open ? BlockOutline.Style.LIME : BlockOutline.Style.ORANGE);
        angler.sendActionBar(open ? Component.text("Open water · Treasure possible", NamedTextColor.GREEN)
                : Component.text("Not open water · Check the 5×5 area", NamedTextColor.GOLD));
    }

    private static Component timing(FishHook hook, Location point) {
        int ticks = hook.getTimeUntilBite();
        boolean approaching = ticks > 0;
        if (!approaching) ticks = hook.getWaitTime();
        // Both counters can be zero at a bite or before the wait starts. Only the bite event confirms a catch window.
        if (ticks <= 0) return Component.text("Watch the bobber", NamedTextColor.AQUA);
        int tenths = Math.ceilDiv(ticks, 2);
        var line = Component.text(approaching ? "Fish approaching" : "Waiting for fish",
                approaching ? NamedTextColor.GREEN : NamedTextColor.AQUA)
                .append(Component.text(" · " + tenths / 10 + "." + tenths % 10 + "s base", NamedTextColor.WHITE));
        // Paper rolls for a slowdown using the block immediately above the bobber.
        var world = point.getWorld();
        int y = point.getBlockY() + 1;
        if (hook.isSkyInfluenced() && y >= world.getMinHeight() && y < world.getMaxHeight()
                && world.getBlockAt(point.getBlockX(), y, point.getBlockZ()).getLightFromSky() < 15) {
            line = line.append(Component.text(" · Covered, slower", NamedTextColor.YELLOW));
        }
        return line;
    }
}
