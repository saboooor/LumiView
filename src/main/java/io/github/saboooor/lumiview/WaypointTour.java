package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/** Follow consecutive waypoints without retaining the book or reading ahead. */
final class WaypointTour implements ActivityLabels.Guide {
    private static final int LEG_TICKS = 2400;
    private final int firstPage;
    private int page;
    private CompassGuide.Signal current;
    private long expiresAt;
    private Vector previous;

    WaypointTour(int page, CompassGuide.Signal signal, long tick) {
        this.firstPage = page;
        this.page = page;
        current = signal;
        expiresAt = tick + LEG_TICKS;
    }

    boolean startedAt(int start, long tick) {
        return firstPage == start && tick < expiresAt;
    }

    @Override
    public boolean advance(Player player, long tick) {
        if (player == null || !player.isOnline() || player.isDead() || !HologramGroup.ACTIVITY.visibleTo(player)
                || !current.local(player) || !CompassGuide.coordinatesVisible(player.getWorld())) return false;
        var inventory = player.getInventory();
        var leads = inventory.getItemInOffHand();
        var book = inventory.getItemInMainHand();
        if (leads.getType() != Material.LEAD || leads.getAmount() != firstPage || !NoteItems.visible(leads)
                || book.getType() != Material.WRITABLE_BOOK || !NoteItems.visible(book)
                || !current.equals(WaypointBook.read(player, book, page))) return false;
        if (tick >= expiresAt) {
            player.sendActionBar(Component.text("Tour paused · Resume on page " + page, NamedTextColor.GRAY));
            return false;
        }
        return step(player, book, tick);
    }

    boolean step(Player player, ItemStack book, long tick) {
        var location = player.getLocation();
        var feet = location.toVector();
        // A single ride can cross multiple waypoints. Count only those visited in page order.
        double after = 0;
        while (true) {
            var point = current.target();
            int x = point.getBlockX(), y = point.getBlockY(), z = point.getBlockZ();
            var zone = new BoundingBox(x - 1, y - 2, z - 1, x + 2, y + 3, z + 2);
            double crossed = previous == null ? -1 : TimeTrial.entry(zone, previous, feet);
            if (crossed < after) {
                if (!zone.contains(feet)) break;
                crossed = 1;
            }
            after = crossed;
            var next = WaypointBook.read(player, book, page + 1);
            if (next == null) {
                player.sendActionBar(Component.text("Tour complete · Reached page " + page, NamedTextColor.GREEN));
                return false;
            }
            page++;
            current = next;
            expiresAt = tick + LEG_TICKS;
        }
        previous = feet;
        return CompassGuide.show(player, current, location);
    }
}
