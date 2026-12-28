package io.github.saboooor.lumiview;

import io.papermc.paper.event.block.TargetHitEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Chunk;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/** Read the score of this hit, even if a previous shot is still powering the target. */
final class TargetScores implements Listener {
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(TargetHitEvent event) {
        var shot = event.getEntity();
        if (!(shot.getShooter() instanceof Player player) || !player.isOnline() || player.isDead()
                || !HologramGroup.ACTIVITY.visibleTo(player)) return;
        var target = event.getHitBlock();
        if (target == null) return;
        var point = target.getLocation();
        if (player.getWorld() != point.getWorld() || !player.isChunkSent(Chunk.getChunkKey(point))) return;
        int score = event.getSignalStrength();
        var line = score == 15 ? Component.text("Bullseye · 15/15", NamedTextColor.GOLD)
                : Component.text("Target · " + score + "/15", NamedTextColor.YELLOW);
        var origin = shot.getOrigin();
        if (origin != null && origin.getWorld() == point.getWorld()) {
            double range = origin.distance(point.add(.5, .5, .5));
            if (Double.isFinite(range)) {
                line = line.append(Component.text(" · " + Math.round(range * 10) / 10.0 + " blocks", NamedTextColor.AQUA));
            }
        }
        player.sendActionBar(line);
    }
}
