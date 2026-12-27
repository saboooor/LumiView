package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.DecoratedPot;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.DecoratedPotInventory;
import org.bukkit.inventory.ItemStack;

/** Confirm a one-item deposit before reporting the fill level to the depositor. */
final class PotDeposits implements Listener {
    private final LumiViewPlugin plugin;
    private final ActivityLabels labels;

    PotDeposits(LumiViewPlugin plugin, ActivityLabels labels) {
        this.plugin = plugin;
        this.labels = labels;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeposit(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.useInteractedBlock() == Event.Result.DENY
                || event.useItemInHand() == Event.Result.DENY) return;
        Block block = event.getClickedBlock();
        if (block == null || block.getType() != Material.DECORATED_POT) return;
        ItemStack item = event.getItem();
        if (item == null || item.isEmpty()) return;
        Player player = event.getPlayer();
        DecoratedPotInventory inventory = visiblePot(player, block);
        if (inventory == null) return;
        ItemStack before = inventory.getItem();
        boolean empty = before == null || before.isEmpty();
        if (!empty && !item.isSimilar(before)) return;
        int count = empty ? 0 : before.getAmount();
        if (count >= Math.min(item.getMaxStackSize(), inventory.getMaxStackSize())) return;
        ItemStack offered = item.clone();
        Bukkit.getScheduler().runTask(plugin, () -> {
            DecoratedPotInventory current = visiblePot(player, block);
            if (current == null) return;
            ItemStack after = current.getItem();
            if (after == null || after.getAmount() != count + 1 || !offered.isSimilar(after)) return;
            int limit = Math.min(after.getMaxStackSize(), current.getMaxStackSize());
            boolean full = after.getAmount() >= limit;
            Component text = Component.text("Pot · " + after.getAmount() + "/" + limit + (full ? " · Full" : ""),
                    full ? NamedTextColor.GREEN : NamedTextColor.GOLD);
            labels.showPrivateText(player, block.getLocation().add(.5, 1.15, .5), text, 30);
        });
    }

    private static DecoratedPotInventory visiblePot(Player player, Block block) {
        if (!player.isOnline() || !HologramGroup.ACTIVITY.visibleTo(player)
                || player.getWorld() != block.getWorld()) return null;
        int x = block.getX() >> 4, z = block.getZ() >> 4;
        if (!block.getWorld().isChunkLoaded(x, z) || !player.isChunkSent(Chunk.getChunkKey(x, z))
                || player.getEyeLocation().distanceSquared(block.getLocation().add(.5, .5, .5)) > 8 * 8) return null;
        if (!(block.getState(false) instanceof DecoratedPot pot) || pot.getLootTable() != null) return null;
        return pot.getInventory();
    }
}
