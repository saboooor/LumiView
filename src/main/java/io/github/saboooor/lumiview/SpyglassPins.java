package io.github.saboooor.lumiview;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;

/** A single temporary marker per player, fixed to the point seen through the spyglass. */
final class SpyglassPins implements Listener, SneakInspections.Tool {
    static final int PERIOD = 5;
    static final List<String> OPTIONS = List.of("status", "share", "copy", "stop", "clear");
    private static final int RANGE = 64;
    private static final int LIFETIME = 30 * 20;
    private enum Access { PRIVATE, SHARED, COPY }
    record Destination(Location block, String caption) {}
    private record Mark(Location point, BlockFace face, Location block, long expiresAt, String caption) {
        Component labeled(Component body) {
            return caption == null ? body : Component.text(caption, NamedTextColor.GOLD).appendNewline().append(body);
        }
    }
    private record Pin(int id, Mark mark, int distance, Access access) {
        Pin withAccess(Access value) { return new Pin(id, mark, distance, value); }
    }

    private final PacketHolograms.Sender sender;
    private final boolean sharing;
    private final BlockMeasurements measurements;
    private final Map<UUID, Pin> pins = new HashMap<>();
    private long tick;

    SpyglassPins(PacketHolograms.Sender sender, boolean sharing, BlockMeasurements measurements) {
        this.sender = sender;
        this.sharing = sharing;
        this.measurements = measurements;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        Player player = event.getPlayer();
        if (!event.isSneaking() || !player.hasActiveItem() || player.getActiveItem().getType() != Material.SPYGLASS
                || !HologramGroup.ACTIVITY.visibleTo(player) || player.isDead()) return;
        var offhand = player.getInventory().getItemInOffHand();
        if (measurements != null && offhand.getType() == Material.STRING) {
            measurements.mark(player, RANGE, null);
            return;
        }
        clear(player);
        Location eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, RANGE);
        if (hit == null) return;
        Location point = hit.getHitPosition().toLocation(eye.getWorld());
        double distance = point.distance(eye);
        if (distance <= 2) return;

        // The hit point on an upper, south or east face can round into the adjacent block.
        var mark = new Mark(point, hit.getHitBlockFace(), hit.getHitBlock().getLocation(), tick + LIFETIME, caption(offhand));
        place(player, mark, distance, Access.PRIVATE);
    }

    static String caption(ItemStack tag) {
        if (tag.getType() != Material.NAME_TAG || ItemComponents.hidesName(tag)) return null;
        var name = ItemComponents.customName(tag);
        if (name == null) return null;
        // Copies get one plain line. Never forward item formatting, commands or hover data.
        String plain = PlainTextComponentSerializer.plainText().serialize(name).replaceAll("[\\p{Z}\\p{C}§]+", " ").strip();
        return plain.isEmpty() ? null : ActivityLabels.abbreviate(plain);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        clear(event.getEntity());
    }

    // A lowered spyglass uses an existing marker. Zooming still places a new one.
    @Override
    public void inspect(Player viewer, ItemStack held) {
        if (pins.isEmpty() || held.getType() != Material.SPYGLASS) return;
        Material other = viewer.getInventory().getItemInOffHand().getType();
        if (measurements != null && other == Material.STRING) {
            Destination marker = destination(viewer);
            if (marker != null) measurements.mark(viewer, RANGE, marker.block());
        } else if (sharing && other == Material.PAPER && visible(viewer)
                && viewer.hasPermission("lumiview.toggle") && copy(viewer)) {
            viewer.sendActionBar(Component.text("Marker copied", NamedTextColor.GREEN));
        }
    }

    void clear(Player player) {
        Pin previous = pins.remove(player.getUniqueId());
        if (previous != null) sender.destroy(player, previous.id());
    }

    private void place(Player player, Mark mark, double distance, Access access) {
        Location label = Sightline.label(mark.point(), mark.face());
        Pin pin = new Pin(sender.nextEntityId(), mark, (int) Math.round(distance), access);
        sender.spawnText(player, pin.id(), UUID.randomUUID(), label, mark.labeled(text(pin.distance())), ActivityLabels.BACKGROUND_ARGB,
                0f, .8f, Display.Billboard.CENTER);
        pins.put(player.getUniqueId(), pin);
    }

    private static Component text(int blocks) {
        return Component.text("◆ " + blocks + " blocks", NamedTextColor.AQUA);
    }

    private double remaining(Player player, Mark mark) {
        if (tick >= mark.expiresAt() || !HologramGroup.ACTIVITY.visibleTo(player) || player.isDead()
                || !mark.point().isWorldLoaded() || player.getWorld() != mark.point().getWorld()
                || !player.isChunkSent(Chunk.getChunkKey(mark.block()))) return 0;
        return player.getEyeLocation().distance(mark.point());
    }

    Destination destination(Player player) {
        Pin pin = pins.get(player.getUniqueId());
        if (pin == null || remaining(player, pin.mark()) <= 2) return null;
        return new Destination(pin.mark().block().clone(), pin.mark().caption());
    }

    void command(Player player, String label, String[] args) {
        String action = args.length == 2 ? args[1].toLowerCase(Locale.ROOT) : "";
        Pin pin = pins.get(player.getUniqueId());
        if (!OPTIONS.contains(action)) {
            String options = sharing ? "<" + String.join("|", OPTIONS) + ">" : "<status|clear>";
            player.sendMessage(Component.text("Use /" + label + " pin " + options + ".", NamedTextColor.GRAY));
        } else if (action.equals("status")) {
            player.sendMessage(status(player, pin, label));
        } else if (action.equals("clear")) {
            clear(player);
            player.sendMessage(Component.text("Marker cleared.", NamedTextColor.GRAY));
        } else if (!sharing) {
            player.sendMessage(Component.text("Marker sharing is disabled on this server.", NamedTextColor.GRAY));
        } else if (action.equals("stop")) {
            if (pin != null && pin.access() == Access.SHARED) pins.put(player.getUniqueId(), pin.withAccess(Access.PRIVATE));
            player.sendMessage(Component.text("Marker sharing off. Existing copies keep their timer.", NamedTextColor.GRAY));
        } else if (!visible(player) || !HologramGroup.ACTIVITY.visibleTo(player) || player.isDead()) {
            player.sendMessage(Component.text("You must be visible with activity hints enabled.", NamedTextColor.GRAY));
        } else if (action.equals("copy")) {
            if (copy(player)) player.sendMessage(Component.text("Marker copied for the remaining time.", NamedTextColor.GREEN));
            else player.sendMessage(Component.text("Aim at a player within five blocks who is sharing a marker.", NamedTextColor.GRAY));
        } else if (pin == null || pin.access() == Access.COPY || remaining(player, pin.mark()) <= 2) {
            player.sendMessage(Component.text("Mark a spot yourself with a spyglass first.", NamedTextColor.GRAY));
        } else {
            pins.put(player.getUniqueId(), pin.withAccess(Access.SHARED));
            player.sendMessage(pin.mark().labeled(Component.text("Nearby players can aim at you and run /" + label + " pin copy. ",
                    NamedTextColor.GREEN).append(Component.text("[Stop]", NamedTextColor.AQUA)
                    .clickEvent(ClickEvent.runCommand("/" + label + " pin stop")))));
        }
    }

    private Component status(Player player, Pin pin, String label) {
        if (pin == null || remaining(player, pin.mark()) <= 2) {
            return Component.text("No active marker. Press sneak while zoomed with a spyglass.", NamedTextColor.GRAY);
        }
        String state = switch (pin.access()) {
            case PRIVATE -> "Private marker";
            case SHARED -> visible(player) ? "Shared marker" : "Sharing paused";
            case COPY -> "Copied marker";
        };
        String time = ActivityLabels.duration((int) (pin.mark().expiresAt() - tick));
        String bearing = CompassReading.bearing(player.getLocation(), pin.mark().block());
        return pin.mark().labeled(Component.text(state + " · " + time + " left ", NamedTextColor.AQUA)
                .append(Component.text("[Refresh]", NamedTextColor.GOLD).clickEvent(ClickEvent.runCommand("/" + label + " pin status")))
                .appendNewline().append(Component.text(bearing, NamedTextColor.GREEN)));
    }

    private static boolean visible(Player player) {
        return !player.isInvisible() && player.getGameMode() != GameMode.SPECTATOR;
    }

    private boolean copy(Player viewer) {
        Player owner = Sightline.entity(viewer, Player.class, 5);
        if (owner == null || !visible(owner) || !viewer.isTrackedBy(owner) || !owner.canSee(viewer)) return false;
        Pin pin = pins.get(owner.getUniqueId());
        if (pin == null || pin.access() != Access.SHARED || remaining(owner, pin.mark()) <= 2) return false;
        double distance = remaining(viewer, pin.mark());
        if (distance <= 2) return false;
        Pin current = pins.get(viewer.getUniqueId());
        if (current != null && current.mark() == pin.mark()) return true;
        clear(viewer);
        place(viewer, pin.mark(), distance, Access.COPY);
        return true;
    }

    void refresh() {
        tick += PERIOD;
        if (pins.isEmpty()) return;
        var iterator = pins.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            Pin pin = entry.getValue();
            Player player = Bukkit.getPlayer(entry.getKey());
            double distance = remaining(player, pin.mark());
            if (distance <= 2) {
                if (player != null) sender.destroy(player, pin.id());
                iterator.remove();
                continue;
            }
            int blocks = (int) Math.round(distance);
            Access access = pin.access() == Access.SHARED && !visible(player) ? Access.PRIVATE : pin.access();
            if (blocks == pin.distance() && access == pin.access()) continue;
            if (blocks != pin.distance()) sender.updateText(player, pin.id(), pin.mark().labeled(text(blocks)));
            entry.setValue(new Pin(pin.id(), pin.mark(), blocks, access));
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
