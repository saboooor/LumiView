package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Comparator;
import org.bukkit.block.data.type.DaylightDetector;
import org.bukkit.block.data.type.Repeater;
import org.bukkit.block.data.type.Switch;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Brief feedback for manual adjustments, independent of redstone power updates. */
final class RedstoneLabels implements Listener {
    private final LumiViewPlugin plugin;
    private final ActivityLabels labels;

    RedstoneLabels(LumiViewPlugin plugin, ActivityLabels labels) {
        this.plugin = plugin;
        this.labels = labels;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAdjust(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
                || event.useInteractedBlock() == Event.Result.DENY) return;
        Block block = event.getClickedBlock();
        if (block == null) return;
        Material type = block.getType();
        if (type != Material.REPEATER && type != Material.COMPARATOR
                && type != Material.LEVER && type != Material.DAYLIGHT_DETECTOR) return;
        String before = setting(block.getBlockData());
        if (before == null) return;
        Location key = block.getLocation();
        // The click precedes vanilla's update and may instead place a block while sneaking.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!key.isWorldLoaded() || !key.isChunkLoaded() || block.getType() != type) return;
            String after = setting(block.getBlockData());
            if (after == null || before.equals(after)) return;
            double height = type == Material.LEVER ? 1.0 : .55;
            labels.showText(key, key.clone().add(.5, height, .5), Component.text(after, NamedTextColor.RED), 30);
        });
    }

    static String setting(BlockData data) {
        return switch (data) {
            case Repeater repeater -> {
                int delay = repeater.getDelay();
                yield "Delay · " + delay + (delay == 1 ? " redstone tick" : " redstone ticks");
            }
            case Comparator comparator -> comparator.getMode() == Comparator.Mode.SUBTRACT
                    ? "Comparator · Subtract" : "Comparator · Compare";
            case DaylightDetector sensor -> sensor.isInverted() ? "Sensor · Inverted" : "Sensor · Normal";
            case Switch lever -> lever.isPowered() ? "Lever · On" : "Lever · Off";
            default -> null;
        };
    }
}
