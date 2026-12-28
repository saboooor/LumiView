package io.github.saboooor.lumiview;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** A player explicitly offers one tooltip. No viewer ever reads another player's inventory. */
final class ItemPresentations {
    record Presentation(int slot, ItemStack sample, int requested, long until) {}

    record Supplies(int requested, long carried) {
        Component line() {
            var color = carried >= requested ? NamedTextColor.GREEN : carried > 0 ? NamedTextColor.YELLOW : NamedTextColor.RED;
            return Component.text("Requested × " + requested, NamedTextColor.GOLD)
                    .appendNewline().append(Component.text("You carry " + carried + " of this type", color));
        }
    }

    private final Map<UUID, Presentation> active = new HashMap<>();
    private long tick;

    void command(Player owner, String label, String[] args) {
        if (args.length == 2 && args[1].equalsIgnoreCase("stop")) {
            stop(owner);
            owner.sendMessage(Component.text("Item presentation off.", NamedTextColor.GRAY));
            return;
        }
        int requested = 0;
        if (args.length == 2 && args[1].matches("[1-9][0-9]{0,8}")) {
            requested = Integer.parseInt(args[1]);
        } else if (args.length != 1) {
            owner.sendMessage(Component.text("Use /" + label + " present [stop|amount]. Use 1 to 9 digits for a positive amount.", NamedTextColor.GRAY));
            return;
        }
        stop(owner);
        if (!eligible(owner)) {
            owner.sendMessage(Component.text("You must be visible with hover labels enabled to present an item.", NamedTextColor.GRAY));
            return;
        }
        var inventory = owner.getInventory();
        var held = inventory.getItemInMainHand();
        if (held.isEmpty() || ItemComponents.hidesName(held)) {
            owner.sendMessage(Component.text("Hold an item with a visible tooltip.", NamedTextColor.GRAY));
            return;
        }
        active.put(owner.getUniqueId(), new Presentation(inventory.getHeldItemSlot(), held.clone(), requested, tick + 400));
        String message = requested == 0 ? "For 20 seconds, nearby players can sneak and aim at you to see this tooltip. "
                : "Requesting " + requested + " of this type for 20 seconds. Nearby players can sneak and aim at you. ";
        owner.sendMessage(Component.text(message, NamedTextColor.GREEN).append(Component.text("[Stop]", NamedTextColor.AQUA)
                .clickEvent(ClickEvent.runCommand("/" + label + " present stop"))));
    }

    private static boolean eligible(Player player) {
        return player != null && HologramGroup.HOVER.visibleTo(player) && !player.isDead()
                && !player.isInvisible() && player.getGameMode() != GameMode.SPECTATOR;
    }

    void refresh() {
        if (active.isEmpty()) return;
        tick += HoverLabels.PERIOD;
        active.entrySet().removeIf(entry -> {
            Presentation show = entry.getValue();
            return tick >= show.until() || !current(Bukkit.getPlayer(entry.getKey()), show);
        });
    }

    private static boolean current(Player owner, Presentation show) {
        if (!eligible(owner)) return false;
        var inventory = owner.getInventory();
        return show.slot() == inventory.getHeldItemSlot()
                && PacketHolograms.sameStack(show.sample(), inventory.getItemInMainHand());
    }

    // A helper can search only for the explicitly requested material. Never pass along the offered stack.
    Material requestedType(Player viewer) {
        if (active.isEmpty() || viewer.isDead() || !HologramGroup.HOVER.visibleTo(viewer)) return null;
        var owner = Sightline.entity(viewer, Player.class, 5);
        if (owner == null) return null;
        var show = offer(owner, viewer);
        if (show == null || show.requested() == 0) return null;
        if (!current(owner, show)) {
            stop(owner);
            return null;
        }
        return show.sample().getType();
    }

    Presentation offer(Player owner, Player viewer) {
        if (active.isEmpty() || owner == viewer) return null;
        var show = active.get(owner.getUniqueId());
        return show != null && owner.canSee(viewer) ? show : null;
    }

    // Only the viewer sees their own count. Compare the material, never a presenter's private metadata.
    Supplies supplies(Player viewer, Material type, int requested, Supplies previous) {
        if (requested == 0) return null;
        if (previous != null && previous.requested() == requested && tick % 10 != 0) return previous;
        var inventory = viewer.getInventory();
        long carried = 0;
        for (var item : inventory.getStorageContents()) {
            if (item != null && item.getType() == type) carried += item.getAmount();
        }
        var offhand = inventory.getItemInOffHand();
        if (offhand.getType() == type) carried += offhand.getAmount();
        return new Supplies(requested, carried);
    }

    void stop(Player owner) { active.remove(owner.getUniqueId()); }

    void clear() { active.clear(); }
}
