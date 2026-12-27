package io.github.saboooor.lumiview;

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.RespawnAnchor;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;

/** Private charge readings after refuelling or respawning at a respawn anchor. */
final class AnchorCharges implements Listener {
    private final LumiViewPlugin plugin;
    private final ActivityLabels labels;

    AnchorCharges(LumiViewPlugin plugin, ActivityLabels labels) {
        this.plugin = plugin;
        this.labels = labels;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCharge(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getMaterial() != Material.GLOWSTONE
                || event.useInteractedBlock() == Event.Result.DENY || event.useItemInHand() == Event.Result.DENY) return;
        Block block = event.getClickedBlock();
        Player player = event.getPlayer();
        if (block == null || block.getType() != Material.RESPAWN_ANCHOR || !HologramGroup.ACTIVITY.visibleTo(player)
                || !(block.getBlockData() instanceof RespawnAnchor anchor)) return;
        int before = anchor.getCharges();
        if (before >= anchor.getMaximumCharges()) return;
        Location key = block.getLocation();
        Bukkit.getScheduler().runTask(plugin, () -> show(player, key, before + 1));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerPostRespawnEvent event) {
        if (!event.isAnchorSpawn() || event.isMissingRespawnBlock()) return;
        Player player = event.getPlayer();
        if (!HologramGroup.ACTIVITY.visibleTo(player)) return;
        // Request the saved block position without loading or searching for a safe spawn.
        Location spawn = player.getRespawnLocation(false);
        if (spawn == null) return;
        Location key = spawn.toBlockLocation();
        Bukkit.getScheduler().runTaskLater(plugin, () -> show(player, key, 0), 5L);
    }

    private void show(Player player, Location key, int minimum) {
        if (!key.isWorldLoaded() || !ActivityLabels.canInspect(player, key)
                || !(key.getBlock().getBlockData() instanceof RespawnAnchor anchor)) return;
        int count = anchor.getCharges(), maximum = anchor.getMaximumCharges();
        if (count < minimum) return;
        String label = "Anchor · " + count + "/" + maximum;
        Component text = count == 0 ? Component.text(label + " · Empty", NamedTextColor.RED)
                : count == maximum ? Component.text(label + " · Full", NamedTextColor.GREEN)
                : Component.text(label, NamedTextColor.GOLD);
        labels.showPrivateText(player, key.clone().add(.5, 1.15, .5), text, 40);
    }
}
