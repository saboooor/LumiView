package io.github.saboooor.lumiview;

import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** One optional first-line waypoint per visible page, interpreted in the reader's world. */
record WaypointBook(ActivityLabels labels, SpyglassPins pins) implements SneakInspections.Tool {
    private static final Pattern MARK = Pattern.compile(
            "@\\h*([+-]?[0-9]{1,8})\\h+([+-]?[0-9]{1,8})\\h+([+-]?[0-9]{1,8})(?:\\h+(.+))?");

    @Override
    public void inspect(Player player, ItemStack held) {
        if (held.getType() != Material.WRITABLE_BOOK) return;
        var other = player.getInventory().getItemInOffHand();
        var type = other.getType();
        if (type != Material.FEATHER && type != Material.LEAD && type != Material.INK_SAC
                && !(type == Material.SPYGLASS && pins != null)) return;
        if (!NoteItems.visible(other) || !NoteItems.visible(held) || !CompassGuide.coordinatesVisible(player.getWorld())) return;
        if (type == Material.INK_SAC) {
            player.sendMessage(note(player, player.getLocation(), null, "Your position"));
            return;
        }
        if (type == Material.SPYGLASS) {
            var mark = pins.ownDestination(player);
            player.sendMessage(mark == null ? Component.text("Mark a spot yourself with a spyglass first.", NamedTextColor.GRAY)
                    : note(player, mark.block(), mark.caption(), "Spyglass marker"));
            return;
        }
        int page = other.getAmount();
        var signal = read(player, held, page);
        if (signal == null) {
            player.sendActionBar(Component.text("Page " + page + " · Start with @x y z inside this world", NamedTextColor.GRAY));
        } else if (type == Material.LEAD) {
            labels.toggleTour(player, held, page, signal);
        } else {
            labels.toggleGuide(player, signal, null);
        }
    }

    private static boolean reachable(Player player, Location point) {
        var world = player.getWorld();
        return point.getWorld() == world && point.getBlockY() >= world.getMinHeight()
                && point.getBlockY() < world.getMaxHeight() && CompassGuide.withinBorders(player, point);
    }

    static Component note(Player player, Location point, String name, String source) {
        if (!reachable(player, point)) return Component.text("Outside build height or border.", NamedTextColor.GRAY);
        String line = "@" + point.getBlockX() + " " + point.getBlockY() + " " + point.getBlockZ()
                + (name == null ? "" : " " + name);
        return Component.text(source + " · ", NamedTextColor.AQUA)
                .append(Component.text("[Copy waypoint]", NamedTextColor.GOLD)
                        .hoverEvent(Component.text(line)).clickEvent(ClickEvent.copyToClipboard(line)));
    }

    static CompassGuide.Signal read(Player player, ItemStack book, int page) {
        if (page < 1 || page > 64) return null;
        var draft = ItemComponents.draft(book);
        if (draft == null) return null;
        var pages = draft.pages();
        if (page > pages.size()) return null;
        // Never join a filtered line to text from the raw page, or search the rest of the book.
        String line = BookReading.textFor(player, pages.get(page - 1)).lines().findFirst().orElse("").strip();
        if (line.length() > 160) return null;
        var match = MARK.matcher(line);
        if (!match.matches()) return null;
        int x = Integer.parseInt(match.group(1)), y = Integer.parseInt(match.group(2)), z = Integer.parseInt(match.group(3));
        var point = new Location(player.getWorld(), x, y, z);
        if (!reachable(player, point)) return null;
        String name = match.group(4) == null ? null : ActivityLabels.caption(Component.text(match.group(4)));
        return new CompassGuide.Signal(Material.WRITABLE_BOOK, false,
                name == null ? "Waypoint " + page : "#" + page + " " + name, point);
    }
}
