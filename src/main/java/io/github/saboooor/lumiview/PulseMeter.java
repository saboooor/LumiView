package io.github.saboooor.lumiview;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.AnaloguePowerable;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Powerable;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

/** Sample only the blocks players select. A signal already high at the start has no known rising edge. */
final class PulseMeter {
    private static final int DURATION = 200;
    private final LumiViewPlugin plugin;
    private final Map<UUID, Reading> readings = new HashMap<>();
    private BukkitTask task;

    PulseMeter(LumiViewPlugin plugin) { this.plugin = plugin; }

    static boolean supports(BlockData data) {
        return data instanceof AnaloguePowerable || data instanceof Powerable;
    }

    private static boolean powered(BlockData data) {
        return data instanceof AnaloguePowerable analogue ? analogue.getPower() > 0 : ((Powerable) data).isPowered();
    }

    private static boolean hasClock(Player player) {
        var other = player.getInventory().getItemInOffHand();
        return other.getType() == Material.CLOCK && NoteItems.visible(other);
    }

    void toggle(Player player, ItemStack torch, Block target, BlockData data) {
        if (!hasClock(player) || !NoteItems.visible(torch)) return;
        var block = target.getLocation();
        var id = player.getUniqueId();
        var current = readings.get(id);
        if (current != null && current.block.equals(block) && current.type == data.getMaterial()) {
            readings.remove(id);
            current.report(player, true);
            return;
        }
        var reading = new Reading(block, data);
        readings.put(id, reading);
        if (task == null) task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        reading.report(player, false);
    }

    private void tick() {
        readings.entrySet().removeIf(entry -> !entry.getValue().sample(Bukkit.getPlayer(entry.getKey())));
        if (readings.isEmpty()) {
            task.cancel();
            task = null;
        }
    }

    private static final class Reading {
        final Location block;
        final Material type;
        boolean high;
        int age;
        int pulses;
        int start;
        int width;
        int period;

        Reading(Location block, BlockData data) {
            this.block = block;
            this.type = data.getMaterial();
            high = powered(data);
        }

        boolean sample(Player player) {
            if (player == null || !block.isWorldLoaded() || !ActivityLabels.canInspect(player, block) || !hasClock(player)) return false;
            var data = block.getBlock().getBlockData();
            if (data.getMaterial() != type || !supports(data)) return false;
            age++;
            boolean on = powered(data);
            if (!high && on) {
                if (start > 0) period = age - start;
                start = age;
                pulses++;
            } else if (high && !on && start > 0) {
                width = age - start;
            }
            high = on;
            if (age % 20 == 0) report(player, age == DURATION);
            return age < DURATION;
        }

        void report(Player player, boolean done) {
            String text = (done ? "Finished" : "Timing · " + (DURATION - age) / 20 + "s") + " · Pulses " + pulses;
            if (width > 0) text += " · High " + width + "t";
            if (period > 0) text += " · Cycle " + period + "t";
            player.sendActionBar(Component.text(text, done ? NamedTextColor.GREEN : NamedTextColor.AQUA));
        }
    }
}
