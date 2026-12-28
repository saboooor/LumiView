package io.github.saboooor.lumiview;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerToggleSneakEvent;

/** A single temporary marker per player, fixed to the point seen through the spyglass. */
final class SpyglassPins implements Listener {
    static final int PERIOD = 5;
    private static final int RANGE = 64;
    private static final int LIFETIME = 30 * 20;
    private record Pin(int id, Location point, long chunk, int distance, long expiresAt) {}

    private final PacketHolograms.Sender sender;
    private final Map<UUID, Pin> pins = new HashMap<>();
    private long tick;

    SpyglassPins(PacketHolograms.Sender sender) {
        this.sender = sender;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        Player player = event.getPlayer();
        if (!event.isSneaking() || !player.hasActiveItem() || player.getActiveItem().getType() != Material.SPYGLASS
                || !HologramGroup.ACTIVITY.visibleTo(player) || player.isDead()) return;
        Pin previous = pins.remove(player.getUniqueId());
        if (previous != null) sender.destroy(player, previous.id());

        Location eye = player.getEyeLocation();
        var direction = eye.getDirection();
        double range = Sightline.loadedRange(eye, direction, RANGE, player);
        if (range <= 0) return;
        var hit = eye.getWorld().rayTraceBlocks(eye, direction, range, FluidCollisionMode.NEVER, false);
        if (hit == null || hit.getHitBlock() == null || hit.getHitBlockFace() == null) return;
        var block = hit.getHitBlock();
        long chunk = Chunk.getChunkKey(block.getX() >> 4, block.getZ() >> 4);
        Location point = hit.getHitPosition().toLocation(eye.getWorld());
        double distance = point.distance(eye);
        if (distance <= 2 || distance > range || !player.isChunkSent(chunk)) return;

        // Keep the text outside the hit face, including when looking up at a ceiling.
        BlockFace face = hit.getHitBlockFace();
        Location label = point.clone().add(face.getDirection().multiply(face == BlockFace.DOWN ? .5 : .1));
        Pin pin = new Pin(sender.nextEntityId(), point, chunk, (int) Math.round(distance), tick + LIFETIME);
        sender.spawnText(player, pin.id(), UUID.randomUUID(), label, text(pin.distance()), ActivityLabels.BACKGROUND_ARGB,
                0f, .8f, Display.Billboard.CENTER);
        pins.put(player.getUniqueId(), pin);
    }

    private static Component text(int blocks) {
        return Component.text("◆ " + blocks + " blocks", NamedTextColor.AQUA);
    }

    private double remaining(Player player, Pin pin) {
        if (tick >= pin.expiresAt() || !HologramGroup.ACTIVITY.visibleTo(player) || player.isDead()
                || !pin.point().isWorldLoaded() || player.getWorld() != pin.point().getWorld()
                || !player.isChunkSent(pin.chunk())) return 0;
        return player.getEyeLocation().distance(pin.point());
    }

    void refresh() {
        tick += PERIOD;
        if (pins.isEmpty()) return;
        var iterator = pins.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            Pin pin = entry.getValue();
            Player player = Bukkit.getPlayer(entry.getKey());
            double distance = remaining(player, pin);
            if (distance <= 2) {
                if (player != null) sender.destroy(player, pin.id());
                iterator.remove();
                continue;
            }
            int blocks = (int) Math.round(distance);
            if (blocks != pin.distance()) {
                sender.updateText(player, pin.id(), text(blocks));
                entry.setValue(new Pin(pin.id(), pin.point(), pin.chunk(), blocks, pin.expiresAt()));
            }
        }
    }

    void forgetViewer(UUID id) { pins.remove(id); }

    void disable() {
        pins.forEach((viewer, pin) -> {
            Player player = Bukkit.getPlayer(viewer);
            if (player != null) sender.destroy(player, pin.id());
        });
        pins.clear();
    }
}
