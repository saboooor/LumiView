package io.github.saboooor.lumiview;

import io.papermc.paper.entity.Leashable;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Ghast;
import org.bukkit.entity.HappyGhast;
import org.bukkit.entity.Player;

/** Follow a single lead attached directly to the viewer while they walk away. */
record LeashGauge(Leashable target, long expiresAt) {
    static LeashGauge start(Player player, long tick) {
        var target = Sightline.entity(player, Leashable.class, 16);
        if (target == null) return null;
        var gauge = new LeashGauge(target, tick + 200);
        return gauge.show(player) ? gauge : null;
    }

    boolean show(Player player) {
        if (player == null || player.isDead() || player.getGameMode() == GameMode.SPECTATOR
                || !HologramGroup.ACTIVITY.visibleTo(player)
                || player.getInventory().getItemInMainHand().getType() != Material.LEAD
                || !target.isValid() || target.isInvisible() || target.getWorld() != player.getWorld()
                || !Sightline.tracked(player, target) || !target.isLeashed() || target.getLeashHolder() != player) return false;
        // Vanilla compares the two bounding box centers, including any vertical separation.
        double distance = target.getBoundingBox().getCenter().distance(player.getBoundingBox().getCenter());
        int limit = target instanceof HappyGhast || target instanceof Ghast ? 16 : 12;
        player.sendActionBar(reading(distance, limit));
        return true;
    }

    static Component reading(double distance, int limit) {
        long tenths = Math.round(distance * 10);
        var color = distance >= limit - 1 ? NamedTextColor.RED
                : distance >= limit - 3 ? NamedTextColor.YELLOW : NamedTextColor.GREEN;
        return Component.text("Lead · " + tenths / 10 + "." + tenths % 10 + " blocks · Default limit " + limit, color);
    }
}
