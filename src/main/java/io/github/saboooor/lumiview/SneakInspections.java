package io.github.saboooor.lumiview;

import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;

/** Read one main-hand mirror for all enabled inspections. Using a spyglass is a separate gesture. */
record SneakInspections(List<Tool> tools) implements Listener {
    interface Tool {
        void inspect(Player player, ItemStack held);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        Player player = event.getPlayer();
        if (!event.isSneaking() || player.isDead() || player.hasActiveItem() || !HologramGroup.ACTIVITY.visibleTo(player)) return;
        ItemStack held = player.getInventory().getItemInMainHand();
        if (held.isEmpty()) return;
        for (var tool : tools) tool.inspect(player, held);
    }
}
