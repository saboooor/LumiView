package io.github.saboooor.lumiview;

import io.papermc.paper.datacomponent.item.LodestoneTracker;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;

/** A live reading belongs to one destination. Never switch to a different signal mid-walk. */
record CompassGuide(Signal signal, SpyglassPins pins, long expiresAt) implements ActivityLabels.Guide {
    record Signal(Material tool, boolean bound, String name, Location target) {
        boolean local(Player player) {
            return target != null && target.isWorldLoaded() && target.getWorld() == player.getWorld();
        }
    }

    static boolean coordinatesVisible(World world) {
        return Boolean.FALSE.equals(world.getGameRuleValue(GameRules.REDUCED_DEBUG_INFO));
    }

    static boolean withinBorders(Player player, Location point) {
        var border = player.getWorldBorder();
        return point.getWorld().getWorldBorder().isInside(point) && (border == null || border.isInside(point));
    }

    static Signal read(Player player, Material type, LodestoneTracker tracker, SpyglassPins pins) {
        if (type == Material.RECOVERY_COMPASS) return new Signal(type, false, "Last death", player.getLastDeathLocation());
        if (tracker != null) return new Signal(type, true, "Lodestone", tracker.location());
        var marker = pins == null ? null : pins.destination(player);
        if (marker == null) return null;
        return new Signal(type, false, marker.caption() == null ? "Spyglass marker" : marker.caption(), marker.block());
    }

    @Override
    public boolean advance(Player player, long tick) {
        if (player == null || tick >= expiresAt || !player.isOnline() || player.isDead()
                || !HologramGroup.ACTIVITY.visibleTo(player)) return false;
        var inventory = player.getInventory();
        var held = inventory.getItemInMainHand();
        if (held.isEmpty() || held.getType() != signal.tool) return false;
        var feather = inventory.getItemInOffHand();
        if (feather.getType() != Material.FEATHER || !NoteItems.visible(feather)) return false;
        if (!signal.local(player)) return false;
        if (signal.tool == Material.FILLED_MAP) return signal.equals(MapPlanning.center(player, held)) && show(player);
        if (signal.tool == Material.WRITABLE_BOOK) {
            return NoteItems.visible(held) && coordinatesVisible(player.getWorld())
                    && signal.equals(WaypointBook.read(player, held, feather.getAmount())) && show(player);
        }
        if (ItemComponents.hidesCompass(held)) return false;
        var tracker = signal.tool == Material.COMPASS ? ItemComponents.lodestone(held) : null;
        if (signal.bound != (tracker != null) || tracker != null && !tracker.tracked()) return false;
        return signal.equals(read(player, signal.tool, tracker, pins)) && show(player);
    }

    boolean show(Player player) {
        return show(player, signal, player.getLocation());
    }

    static boolean show(Player player, Signal signal, Location feet) {
        var target = signal.target;
        String turn = turn(feet, target);
        var text = Component.text(signal.name + " · ", NamedTextColor.AQUA);
        if (!turn.isEmpty()) text = text.append(Component.text(turn + " · ", NamedTextColor.GOLD));
        boolean elevation = signal.tool != Material.FILLED_MAP;
        player.sendActionBar(text.append(Component.text(CompassReading.bearing(feet, target, elevation), NamedTextColor.GREEN)));
        return !turn.isEmpty() || elevation && feet.getBlockY() != target.getBlockY();
    }

    static String turn(Location feet, Location target) {
        if (feet.getBlockX() == target.getBlockX() && feet.getBlockZ() == target.getBlockZ()) return "";
        // Minecraft yaw is zero facing south and increases to the right. Aim at the block center.
        double dx = target.getBlockX() + .5 - feet.getX();
        double dz = target.getBlockZ() + .5 - feet.getZ();
        double delta = Math.IEEEremainder(Math.toDegrees(Math.atan2(-dx, dz)) - feet.getYaw(), 360);
        long degrees = Math.round(Math.abs(delta));
        if (degrees <= 5) return "Ahead";
        if (degrees >= 175) return "Turn around";
        return (delta > 0 ? "Right " : "Left ") + degrees + "°";
    }
}
