package io.github.saboooor.lumiview;

import java.math.BigInteger;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableSet;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** A player explicitly offers one tooltip or asks for a material. */
final class ItemPresentations {
    private static final Pattern AMOUNT = Pattern.compile("[1-9][0-9]{0,8}");

    // A named request has no sample. It remains active only while the selected slot stays empty.
    record Presentation(int slot, ItemStack sample, int requested, long until, Material wanted, UUID recipient) {
        Material type() { return wanted != null ? wanted : sample.getType(); }
    }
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

    private static int amountIndex(String[] args) {
        return args.length > 1 && args[1].equalsIgnoreCase("private") ? 2 : 1;
    }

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
        int start = amountIndex(args);
        boolean direct = start == 2;
        // A failed switch to private sharing must not leave an earlier public offer running.
        if (direct) stop(owner);
        int requested = 0;
        Material wanted = null;
        BigInteger required = null;
        if (args.length > start && AMOUNT.matcher(args[start]).matches()) {
            requested = Integer.parseInt(args[start]);
            if (args.length > start + 1) {
                wanted = material(String.join("_", List.of(args).subList(start + 1, args.length)));
                if (wanted == null) {
                    owner.sendMessage(Component.text("Use an exact item ID, such as /" + label + " present "
                            + (direct ? "private " : "") + "64 oak_log.",
                            NamedTextColor.GRAY));
                    return;
                }
            }
        } else if (args.length == start + 1 && List.of("fill", "shell", "border").contains(args[start].toLowerCase(Locale.ROOT))) {
            required = buildingCost(owner, label, args[start], measurements);
            if (required == null) return;
        } else if (args.length != start) {
            String options = direct ? "private [amount [item]|fill|shell|border]"
                    : "[status|stop|private|amount [item]|list [packed]|fill|shell|border]";
            owner.sendMessage(Component.text("Use /" + label + " present " + options
                    + ". Use 1 to 9 digits for a positive amount.", NamedTextColor.GRAY));
            return;
        }
        if (!direct) stop(owner);
        if (!eligible(owner)) {
            owner.sendMessage(Component.text("You must be visible with hover labels enabled to present an item.", NamedTextColor.GRAY));
            return;
        }
        UUID recipient = null;
        if (direct) {
            var partner = Sightline.sharingPartner(owner);
            if (!HologramGroup.HOVER.visibleTo(partner)) {
                owner.sendMessage(Component.text("Nothing shared. Aim at a player within five blocks with hover labels enabled.",
                        NamedTextColor.GRAY));
                return;
            }
            recipient = partner.getUniqueId();
        }
        var inventory = owner.getInventory();
        var held = inventory.getItemInMainHand();
        if (wanted != null) {
            if (!held.isEmpty()) {
                owner.sendMessage(Component.text("Empty your main hand to request an item by name.", NamedTextColor.GRAY));
                return;
            }
            active.put(owner.getUniqueId(), new Presentation(inventory.getHeldItemSlot(), null, requested, tick + 400, wanted, recipient));
            var message = Component.text((direct ? "Private · " : "") + "Requesting " + requested + " × ", NamedTextColor.GREEN)
                    .append(Component.translatable(wanted, NamedTextColor.WHITE))
                    .append(Component.text(" for 20 seconds. Keep your main hand empty. "));
            owner.sendMessage(controls(message, label, "Status"));
            return;
        }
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
        active.put(owner.getUniqueId(), new Presentation(inventory.getHeldItemSlot(), held.clone(), requested, tick + 400, null, recipient));
        String audience = direct ? "Only the player you aimed at" : "Nearby players";
        String message = (requested == 0 ? "Showing this tooltip" : "Requesting " + requested + " of this type")
                + " for 20 seconds. " + audience + " can sneak and aim at you. ";
        owner.sendMessage(controls(Component.text(message, NamedTextColor.GREEN), label, "Status"));
    }

    static Material material(String name) {
        String key = name.toUpperCase(Locale.ROOT);
        if (key.startsWith("MINECRAFT:")) key = key.substring("MINECRAFT:".length());
        if (key.startsWith("LEGACY_")) return null;
        var type = Material.getMaterial(key);
        return type != null && type.isItem() && !type.isAir() ? type : null;
    }

    // Build the sorted index on the first material lookup from tab completion.
    private static final class Items {
        private static final NavigableSet<String> IDS = new TreeSet<>();
        static {
            for (Material type : Material.values()) {
                if (material(type.name()) != null) IDS.add(type.name().toLowerCase(Locale.ROOT));
            }
        }
    }

    static List<String> itemOptions(String[] args) {
        int start = amountIndex(args);
        if (args.length <= start + 1 || !AMOUNT.matcher(args[start]).matches()) return List.of();
        if (args.length == start + 2 && args[start + 1].isEmpty()) return List.of("oak_log", "stone", "iron_ingot", "torch", "bread");
        return complete(Items.IDS, args);
    }

    static List<String> complete(NavigableSet<String> names, String[] args) {
        String input = String.join("_", List.of(args).subList(amountIndex(args) + 1, args.length)).toLowerCase(Locale.ROOT);
        String namespace = input.startsWith("minecraft:") ? "minecraft:" : "";
        String prefix = input.substring(namespace.length());
        // The client only replaces the final word, including when earlier words use spaces.
        int offset = input.length() - args[args.length - 1].length();
        return names.tailSet(prefix, true).stream().takeWhile(name -> name.startsWith(prefix))
                .limit(32).map(name -> (namespace + name).substring(offset)).toList();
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
        var heading = Component.text((show.recipient() == null ? "Presenting · " : "Private · ")
                + ActivityLabels.duration(show.until() - tick) + " left ", NamedTextColor.AQUA);
        var text = controls(heading, label, "Refresh").appendNewline()
                .append(Component.text("Hotbar " + (show.slot() + 1) + " · ", NamedTextColor.GRAY))
                .append(Component.translatable(show.type(), NamedTextColor.WHITE));
        if (show.wanted() == null) text = text.append(Component.text(" × " + show.sample().getAmount(), NamedTextColor.WHITE));
        else text = text.append(Component.text(" · Empty hand", NamedTextColor.GRAY));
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
                + " measure or try the fill option.", NamedTextColor.GRAY));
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
        if (show.recipient() != null) {
            var viewer = Bukkit.getPlayer(show.recipient());
            if (!eligible(viewer) || owner.getWorld() != viewer.getWorld()
                    || !owner.isTrackedBy(viewer) || !viewer.isTrackedBy(owner)
                    || !owner.canSee(viewer) || !viewer.canSee(owner)) return false;
        }
        var inventory = owner.getInventory();
        if (show.slot() != inventory.getHeldItemSlot()) return false;
        var held = inventory.getItemInMainHand();
        return show.wanted() != null ? held.isEmpty() : PacketHolograms.sameStack(show.sample(), held);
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
        return new Request(show.type(), show.requested());
    }

    Presentation offer(Player owner, Player viewer) {
        if (active.isEmpty() || owner == viewer) return null;
        var show = active.get(owner.getUniqueId());
        if (show == null || show.recipient() != null && !show.recipient().equals(viewer.getUniqueId())) return null;
        return owner.canSee(viewer) ? show : null;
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

    void forget(Player player) {
        stop(player);
        if (!active.isEmpty()) {
            UUID id = player.getUniqueId();
            active.values().removeIf(show -> id.equals(show.recipient()));
        }
    }

    void clear() { active.clear(); }
}
