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
import org.bukkit.inventory.ItemStack;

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

    static Component dimensions(Location first, Location last, ItemStack sample) {
        long x = Math.abs((long) last.getBlockX() - first.getBlockX()) + 1;
        long y = Math.abs((long) last.getBlockY() - first.getBlockY()) + 1;
        long z = Math.abs((long) last.getBlockZ() - first.getBlockZ()) + 1;
        // Teleports between world borders in tall custom dimensions can exceed a long.
        BigInteger volume = volume(x, y, z);
        boolean estimate = !sample.isEmpty() && sample.getType().isBlock() && PacketHolograms.tooltipItem(sample) != null;
        int size = estimate ? sample.getMaxStackSize() : 0;
        String units = volume.equals(BigInteger.ONE) ? " block" : " blocks";
        Component result = Component.text("X " + x + " · Y " + y + " · Z " + z, NamedTextColor.AQUA)
                .append(Component.newline()).append(Component.text(volume + units + stacks(volume, size), NamedTextColor.GREEN));
        if (!estimate || x <= 2 || y <= 2 || z <= 2) return result;
        BigInteger shell = volume.subtract(volume(x - 2, y - 2, z - 2));
        return result.append(Component.newline()).append(Component.text("Shell " + shell + stacks(shell, size), NamedTextColor.GOLD));
    }

    private static BigInteger volume(long x, long y, long z) {
        return BigInteger.valueOf(x).multiply(BigInteger.valueOf(y)).multiply(BigInteger.valueOf(z));
    }

    private static String stacks(BigInteger blocks, int size) {
        if (size <= 1 || blocks.compareTo(BigInteger.valueOf(size)) < 0) return "";
        var parts = blocks.divideAndRemainder(BigInteger.valueOf(size));
        return " · " + parts[0] + "×" + size + (parts[1].signum() == 0 ? "" : " + " + parts[1]);
    }
}
