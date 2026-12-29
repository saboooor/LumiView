package io.github.saboooor.lumiview;

import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;

/** Confirm offhand shopping goals against the inventory after Paper finishes the pickup. */
final class PickupGoals implements Listener {
    private final LumiViewPlugin plugin;
    private final Map<Player, Map<Material, Integer>> pending = new IdentityHashMap<>();

    PickupGoals(LumiViewPlugin plugin) { this.plugin = plugin; }

    private static boolean enabled(Player player) {
        return player.isOnline() && !player.isDead() && player.getGameMode() != GameMode.SPECTATOR
                && HologramGroup.DROPS.visibleTo(player) && HologramGroup.ACTIVITY.visibleTo(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        var inventory = player.getInventory();
        var book = inventory.getItemInOffHand();
        if (book.getType() != Material.WRITABLE_BOOK || !enabled(player)) return;
        var drop = event.getItem();
        if (drop.isInvisible() || !player.canSee(drop)) return;
        var owner = drop.getOwner();
        if (owner != null && !owner.equals(player.getUniqueId())) return;
        var item = drop.getItemStack();
        if (!NoteItems.visible(item)) return;
        var list = ShelfSearch.from(player, book, 1);
        var type = item.getType();
        int goal = list == null ? 0 : list.quantity(type);
        if (goal == 0) return;
        long before = MatchingStacks.visible(inventory.getStorageContents(), type);
        // Paper exposes just the accepted portion on the item during this event.
        if (before >= goal || before + item.getAmount() < goal) return;
        var goals = pending.computeIfAbsent(player, key -> {
            Bukkit.getScheduler().runTask(plugin, () -> confirm(key));
            return new LinkedHashMap<>();
        });
        goals.put(type, goal);
    }

    private void confirm(Player player) {
        var goals = pending.remove(player);
        if (!enabled(player)) return;
        var list = ShelfSearch.orders(player);
        if (list == null || !list.hasGoals()) return;
        var slots = player.getInventory().getStorageContents();
        var message = new StringBuilder("Goal met");
        int done = 0;
        for (var entry : goals.entrySet()) {
            var type = entry.getKey();
            int goal = entry.getValue();
            if (list.quantity(type) != goal) continue;
            long have = MatchingStacks.visible(slots, type);
            if (have < goal) continue;
            if (++done <= 2) message.append(" · ").append(ItemIds.id(type)).append(' ').append(have).append('/').append(goal);
        }
        if (done == 0) return;
        if (done > 2) message.append(" · +").append(done - 2);
        player.sendActionBar(Component.text(message.toString(), NamedTextColor.GREEN));
    }
}
