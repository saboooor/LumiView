package io.github.saboooor.lumiview;

import io.papermc.paper.event.block.PlayerShearBlockEvent;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerHarvestBlockEvent;
import org.bukkit.event.player.PlayerShearEntityEvent;
import org.bukkit.inventory.ItemStack;

/** Count the visible drops reported by a harvest or shearing event, independent of pickup. */
final class HarvestHints implements Listener {
    private final ActivityLabels labels;

    HarvestHints(ActivityLabels labels) {
        this.labels = labels;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHarvest(PlayerHarvestBlockEvent event) {
        showBlock(event.getPlayer(), event.getHarvestedBlock(), event.getItemsHarvested());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onShearBlock(PlayerShearBlockEvent event) {
        showBlock(event.getPlayer(), event.getBlock(), event.getDrops());
    }

    private void showBlock(Player player, Block block, List<ItemStack> drops) {
        Location base = block.getLocation();
        if (ActivityLabels.canInspect(player, base)) show(player, base.add(.5, 1.2, .5), drops);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onShearEntity(PlayerShearEntityEvent event) {
        Player player = event.getPlayer();
        var entity = event.getEntity();
        if (!entity.isValid() || entity.isInvisible() || !entity.isTrackedBy(player) || !player.canSee(entity)) return;
        Location point = entity.getLocation();
        if (!ActivityLabels.canInspect(player, point.toBlockLocation())) return;
        show(player, point.add(0, entity.getHeight() + .2, 0), event.getDrops());
    }

    private void show(Player player, Location point, List<ItemStack> drops) {
        ItemStack first = null;
        long total = 0;
        boolean mixed = false;
        for (ItemStack drop : drops) {
            if (drop == null || drop.isEmpty() || PacketHolograms.tooltipItem(drop) == null) continue;
            if (first == null) first = drop;
            else if (!first.isSimilar(drop)) mixed = true;
            total += drop.getAmount();
        }
        if (first == null || total <= 0) return;
        if (mixed) {
            labels.showPrivateText(player, point, Component.text("Harvest · " + total + " items", NamedTextColor.GREEN), 40);
        } else {
            labels.showHarvest(player, point, first, total);
        }
    }
}
