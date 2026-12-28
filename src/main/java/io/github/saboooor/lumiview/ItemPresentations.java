package io.github.saboooor.lumiview;

import java.math.BigInteger;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** A player explicitly offers one tooltip. No viewer ever reads another player's inventory. */
final class ItemPresentations {
    record Presentation(int slot, ItemStack sample, int requested, long until) {}
    record Request(Material type, int amount) {}

    record Supplies(int requested, long carried) {
        Component line() {
            var color = carried >= requested ? NamedTextColor.GREEN : carried > 0 ? NamedTextColor.YELLOW : NamedTextColor.RED;
            return Component.text("Requested × " + requested, NamedTextColor.GOLD)
                    .appendNewline().append(Component.text("You carry " + carried + " of this type", color));
        }
    }

    private final Map<UUID, Presentation> active = new HashMap<>();
    private long tick;

    void command(Player owner, String label, String[] args, ActivityLabels measurements) {
        if (args.length == 2 && args[1].equalsIgnoreCase("status")) {
            owner.sendMessage(status(owner, label));
            return;
        }
        if (args.length == 2 && args[1].equalsIgnoreCase("stop")) {
            stop(owner);
            owner.sendMessage(Component.text("Item presentation off.", NamedTextColor.GRAY));
            return;
        }
        int requested = 0;
        BigInteger required = null;
        if (args.length == 2 && args[1].matches("[1-9][0-9]{0,8}")) {
            requested = Integer.parseInt(args[1]);
        } else if (args.length == 2 && List.of("fill", "shell", "border").contains(args[1].toLowerCase(Locale.ROOT))) {
            required = buildingCost(owner, label, args[1], measurements);
            if (required == null) return;
        } else if (args.length != 1) {
            owner.sendMessage(Component.text("Use /" + label + " present [status|stop|amount|fill|shell|border]. Use 1 to 9 digits for a positive amount.", NamedTextColor.GRAY));
            return;
        }
        stop(owner);
        if (!eligible(owner)) {
            owner.sendMessage(Component.text("You must be visible with hover labels enabled to present an item.", NamedTextColor.GRAY));
            return;
        }
        var inventory = owner.getInventory();
        var held = inventory.getItemInMainHand();
        if (required != null) {
            if (!ItemComponents.visibleBlock(held)) {
                owner.sendMessage(Component.text("Hold a block with a visible tooltip in your main hand.", NamedTextColor.GRAY));
                return;
            }
            long carried = MatchingStacks.carried(inventory.getStorageContents(), inventory.getItemInOffHand(), held);
            var shortfall = required.subtract(BigInteger.valueOf(carried));
            if (shortfall.signum() <= 0) {
                owner.sendMessage(Component.text("You already carry enough matching blocks.", NamedTextColor.GREEN));
                return;
            }
            if (shortfall.compareTo(BigInteger.valueOf(999_999_999)) > 0) {
                owner.sendMessage(Component.text("That request is too large. Request up to 999999999 blocks at a time.", NamedTextColor.GRAY));
                return;
            }
            requested = shortfall.intValueExact();
        } else if (held.isEmpty() || ItemComponents.hidesName(held)) {
            owner.sendMessage(Component.text("Hold an item with a visible tooltip.", NamedTextColor.GRAY));
            return;
        }
        active.put(owner.getUniqueId(), new Presentation(inventory.getHeldItemSlot(), held.clone(), requested, tick + 400));
        String message = requested == 0 ? "For 20 seconds, nearby players can sneak and aim at you to see this tooltip. "
                : "Requesting " + requested + " of this type for 20 seconds. Nearby players can sneak and aim at you. ";
        owner.sendMessage(controls(Component.text(message, NamedTextColor.GREEN), label, "Status"));
    }

    private static Component controls(Component message, String label, String action) {
        return message.append(Component.text("[" + action + "]", NamedTextColor.GOLD)
                        .clickEvent(ClickEvent.runCommand("/" + label + " present status")))
                .appendSpace().append(Component.text("[Stop]", NamedTextColor.AQUA)
                        .clickEvent(ClickEvent.runCommand("/" + label + " present stop")));
    }

    private Component status(Player owner, String label) {
        var show = active.get(owner.getUniqueId());
        if (show == null || !current(owner, show)) {
            stop(owner);
            return Component.text("No active item presentation.", NamedTextColor.GRAY);
        }
        // Only report the offered material. No name, lore or nested item data enters chat.
        var heading = Component.text("Presenting · " + ActivityLabels.duration(show.until() - tick) + " left ", NamedTextColor.AQUA);
        var text = controls(heading, label, "Refresh").appendNewline()
                .append(Component.text("Hotbar " + (show.slot() + 1) + " · ", NamedTextColor.GRAY))
                .append(Component.translatable(show.sample().getType(), NamedTextColor.WHITE))
                .append(Component.text(" × " + show.sample().getAmount(), NamedTextColor.WHITE));
        if (show.requested() == 0) return text;
        return text.appendNewline().append(Component.text("Requested × " + show.requested(), NamedTextColor.GOLD));
    }

    private static BigInteger buildingCost(Player owner, String label, String shape, ActivityLabels measurements) {
        if (measurements == null) {
            owner.sendMessage(Component.text("Block measurements are disabled on this server.", NamedTextColor.GRAY));
            return null;
        }
        var size = measurements.lastSize(owner);
        if (size == null) {
            owner.sendMessage(Component.text("Show activity and mark two corners with string first.", NamedTextColor.GRAY));
            return null;
        }
        if (shape.equalsIgnoreCase("fill")) return size.fill();
        if (shape.equalsIgnoreCase(size.outline())) return size.outside(size.fill());
        owner.sendMessage(Component.text("This selection has no " + shape.toLowerCase(Locale.ROOT) + ". Check /" + label
                + " measure or use /" + label + " present fill.", NamedTextColor.GRAY));
        return null;
    }

    private static boolean eligible(Player player) {
        return HologramGroup.HOVER.visibleTo(player) && Sightline.visiblePlayer(player);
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

    Material requestedType(Player viewer) {
        var request = request(viewer);
        return request == null ? null : request.type();
    }

    // A helper can search only for the explicitly requested material. Never pass along the offered stack.
    Request request(Player viewer) {
        if (active.isEmpty() || viewer.isDead() || !HologramGroup.HOVER.visibleTo(viewer)) return null;
        var owner = Sightline.entity(viewer, Player.class, 5);
        if (owner == null) return null;
        var show = offer(owner, viewer);
        if (show == null || show.requested() == 0) return null;
        if (!current(owner, show)) {
            stop(owner);
            return null;
        }
        return new Request(show.sample().getType(), show.requested());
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
            if (MatchingStacks.visibleType(item, type)) carried += item.getAmount();
        }
        var offhand = inventory.getItemInOffHand();
        if (MatchingStacks.visibleType(offhand, type)) carried += offhand.getAmount();
        return new Supplies(requested, carried);
    }

    void stop(Player owner) { active.remove(owner.getUniqueId()); }

    void clear() { active.clear(); }
}
