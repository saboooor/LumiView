package io.github.saboooor.lumiview;

import java.math.BigInteger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;

/** Measure the box between two visible blocks. Never scan or retain the blocks inside it. */
record BlockMeasurements(ActivityLabels labels) implements Listener {
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        var player = event.getPlayer();
        if (!event.isSneaking() || player.isDead() || player.hasActiveItem()
                || !HologramGroup.ACTIVITY.visibleTo(player)
                || player.getInventory().getItemInMainHand().getType() != Material.STRING) return;

        Location eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 12);
        if (hit == null) {
            labels.clearMeasurement(player);
            return;
        }
        var point = Sightline.label(hit.getHitPosition().toLocation(eye.getWorld()), hit.getHitBlockFace());
        labels.measure(player, point, hit.getHitBlock().getLocation());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        labels.clearMeasurement(event.getEntity());
    }

    static Component dimensions(Location first, Location last) {
        long x = Math.abs((long) last.getBlockX() - first.getBlockX()) + 1;
        long y = Math.abs((long) last.getBlockY() - first.getBlockY()) + 1;
        long z = Math.abs((long) last.getBlockZ() - first.getBlockZ()) + 1;
        // Teleports between world borders in tall custom dimensions can exceed a long.
        var volume = BigInteger.valueOf(x).multiply(BigInteger.valueOf(y)).multiply(BigInteger.valueOf(z));
        return Component.text("X " + x + " · Y " + y + " · Z " + z, NamedTextColor.AQUA)
                .append(Component.newline()).append(Component.text(
                        volume + (volume.equals(BigInteger.ONE) ? " block" : " blocks"), NamedTextColor.GREEN));
    }
}
