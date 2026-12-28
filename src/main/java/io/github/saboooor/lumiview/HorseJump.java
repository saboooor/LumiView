package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

/** Full charge on ordinary ground with standard gravity and no effects or obstacles. */
record HorseJump(double height, int ticks) {
    static HorseJump estimate(double strength) {
        // Jump power and air drag use float precision. The server zeros tiny velocities before travel.
        double velocity = (float) Math.clamp(strength, 0, 32);
        double height = 0;
        int ticks = 0;
        while (velocity >= .003) {
            height += velocity;
            velocity = (velocity - .08) * .98f;
            ticks++;
        }
        return new HorseJump(height, ticks);
    }

    void show(Player player, Location feet) {
        player.sendActionBar(Component.text("Full jump ≈ " + Math.round(height * 100) / 100.0 + " blocks", NamedTextColor.AQUA)
                .append(Component.text(" · Peak in " + ticks + (ticks == 1 ? " tick" : " ticks"), NamedTextColor.GOLD)));
        if (height <= 0) return;

        // Offset the ruler to the viewer's left of the horse. Limit particles even for custom mounts.
        double yaw = Math.toRadians(player.getEyeLocation().getYaw());
        var base = feet.clone().add(Math.cos(yaw) * 1.1, 0, Math.sin(yaw) * 1.1);
        var world = base.getWorld();
        int intervals = Math.min(24, (int) Math.ceil(height * 4));
        var line = new Particle.DustOptions(Color.AQUA, 1f);
        var peak = new Particle.DustOptions(Color.ORANGE, 1.8f);
        for (int i = 0; i <= intervals; i++) {
            var point = base.clone().add(0, height * i / intervals, 0);
            if (point.getY() >= world.getMaxHeight()) break;
            if (point.getY() >= world.getMinHeight()) BlockOutline.dot(player, point, i == intervals ? peak : line);
        }
    }
}
