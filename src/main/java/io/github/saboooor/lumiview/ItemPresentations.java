package io.github.saboooor.lumiview;

import java.math.BigInteger;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
final class ItemPresentations implements SneakInspections.Tool {
    private static final Pattern AMOUNT = Pattern.compile("[1-9][0-9]{0,8}");

    // A named request has no sample. It remains active only while the selected slot stays empty.
    record Presentation(int slot, ItemStack sample, int requested, long until, Material wanted, UUID recipient,
                        Presentation replyTo, RequestPlan.Shared shared, GearComparison gear) {
        Component list() { return shared == null ? null : shared.text(); }
        Material type() { return wanted != null ? wanted : sample.getType(); }
        int replyGoal() { return replyTo == null ? 0 : replyTo.goalFor(type()); }

        int goalFor(Material material) {
            if (shared != null) return Math.toIntExact(shared.goals().getOrDefault(material, 0L));
            return type() == material ? requested : 0;
        }

        Component offered() {
            int amount = sample.getAmount();
            return Component.text("Offered " + amount + " · Requested " + replyGoal(),
                    amount >= replyGoal() ? NamedTextColor.GREEN : NamedTextColor.YELLOW);
        }
    }
    // A list searches all of its exact materials together. Only a single request has one total to compare.
    record Request(ShelfSearch search, int amount) {}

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

    void command(Player owner, String label, String[] args, ActivityLabels measurements, boolean notes, boolean storage) {
        if (args.length == 2 && args[1].equalsIgnoreCase("status")) {
            owner.sendMessage(status(owner, label));
            return;
        }
        if (args.length == 2 && args[1].equalsIgnoreCase("stop")) {
            stop(owner);
            owner.sendMessage(Component.text("Item presentation off.", NamedTextColor.GRAY));
            return;
        }
        if (args.length == 2 && args[1].equalsIgnoreCase("compare")) {
            compare(owner, label);
            return;
        }
        if (args.length == 2 && args[1].equalsIgnoreCase("offer")) {
            reply(owner, label);
            return;
        }
        int start = amountIndex(args);
        boolean direct = start == 2;
        // A failed switch to private sharing must not leave an earlier public offer running.
        if (direct) stop(owner);
        boolean missing = direct && args.length >= 3 && args[2].equalsIgnoreCase("missing");
        boolean packed = missing && args.length == 4 && args[3].equalsIgnoreCase("packed");
        boolean shareList = packed || direct && args.length == 3 && (missing || args[2].equalsIgnoreCase("list"));
        if (shareList && !notes) {
            owner.sendMessage(Component.text("Supply notes are disabled on this server.", NamedTextColor.GRAY));
            return;
        }
        if (packed && !storage) {
            owner.sendMessage(Component.text("Carried storage checks are disabled on this server.", NamedTextColor.GRAY));
            return;
        }
        int requested = 0;
        Material wanted = null;
        BigInteger required = null;
        if (args.length > start && AMOUNT.matcher(args[start]).matches()) {
            requested = Integer.parseInt(args[start]);
            if (args.length > start + 1) {
                wanted = ItemIds.parse(args, start + 1, args.length);
                if (wanted == null) {
                    owner.sendMessage(Component.text("Use an exact item ID, such as /" + label + " present "
                            + (direct ? "private " : "") + "64 oak_log.",
                            NamedTextColor.GRAY));
                    return;
                }
            }
        } else if (args.length == start + 1 && List.of("fill", "shell", "border", "frame").contains(args[start].toLowerCase(Locale.ROOT))) {
            required = buildingCost(owner, label, args[start], measurements);
            if (required == null) return;
        } else if (!shareList && args.length != start) {
            String options = direct ? "private [amount [item]|list|missing [packed]|fill|shell|border|frame]"
                    : "[status|stop|private|offer|compare|amount [item]|list [packed]|check [packed]|fill|shell|border|frame]";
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
        if (shareList) {
            if (missing && !HologramGroup.ACTIVITY.visibleTo(owner)) {
                owner.sendMessage(Component.text("Show activity labels to share shortages.", NamedTextColor.GRAY));
                return;
            }
            var list = RequestPlan.share(owner, held, missing ? new RequestPlan(packed, false) : null);
            if (list == null) {
                String hint = missing ? "No shortages to share. Check exact quantities on page one."
                        : "Hold a book and quill with exact goals like ?64x oak_log on page one.";
                owner.sendMessage(Component.text(hint, NamedTextColor.GRAY));
                return;
            }
            share(owner, recipient, label, list, missing ? "Private shortages" : "Private list");
            return;
        }
        if (wanted != null) {
            if (!held.isEmpty()) {
                owner.sendMessage(Component.text("Empty your main hand to request an item by name.", NamedTextColor.GRAY));
                return;
            }
            active.put(owner.getUniqueId(), new Presentation(inventory.getHeldItemSlot(), null, requested,
                    tick + 400, wanted, recipient, null, null, null));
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
            if (shortfall.compareTo(BigInteger.valueOf(RequestPlan.MAX_QUANTITY)) > 0) {
                owner.sendMessage(Component.text("That request is too large. Request up to 999999999 blocks at a time.", NamedTextColor.GRAY));
                return;
            }
            requested = shortfall.intValueExact();
        } else if (held.isEmpty() || ItemComponents.hidesName(held)) {
            owner.sendMessage(Component.text("Hold an item with a visible tooltip.", NamedTextColor.GRAY));
            return;
        }
        active.put(owner.getUniqueId(), new Presentation(inventory.getHeldItemSlot(), held.clone(), requested,
                tick + 400, null, recipient, null, null, null));
        String audience = direct ? "Only the player you aimed at" : "Nearby players";
        String message = (requested == 0 ? "Showing this tooltip" : "Requesting " + requested + " of this type")
                + " for 20 seconds. " + audience + " can sneak and aim at you. ";
        owner.sendMessage(controls(Component.text(message, NamedTextColor.GREEN), label, "Status"));
    }

    void requestPlan(Player builder, String label, ActivityLabels measurements) {
        stop(builder);
        var helper = eligible(builder) && HologramGroup.ACTIVITY.visibleTo(builder)
                ? Sightline.sharingPartner(builder) : null;
        if (!HologramGroup.HOVER.visibleTo(helper) || !HologramGroup.ACTIVITY.visibleTo(helper)) {
            builder.sendMessage(Component.text("Aim at a helper within five blocks. Both need hover and activity labels.",
                    NamedTextColor.GRAY));
            return;
        }
        var list = measurements.planRequest(builder);
        if (list == null) {
            builder.sendMessage(Component.text("Measure first, then hold string or a block with a plan tool like a minecart.",
                    NamedTextColor.GRAY));
            return;
        }
        share(builder, helper.getUniqueId(), label, list, "Private build list");
    }

    private void share(Player owner, UUID recipient, String label, RequestPlan.Shared list, String title) {
        var inventory = owner.getInventory();
        active.put(owner.getUniqueId(), new Presentation(inventory.getHeldItemSlot(), inventory.getItemInMainHand().clone(), 0,
                tick + 400, null, recipient, null, list, null));
        String hold = list.modifier() == null ? "Keep holding the book." : "Keep both items in hand.";
        var text = Component.text(title + " for 20 seconds. " + hold + " ", NamedTextColor.GREEN);
        owner.sendMessage(controls(text, label, "Status").appendNewline().append(list.text()));
    }

    private void compare(Player player, String label) {
        stop(player);
        var partner = eligible(player) ? Sightline.sharingPartner(player) : null;
        if (!eligible(partner)) {
            player.sendMessage(Component.text("Aim at a player within five blocks. Both of you need visible hover labels.",
                    NamedTextColor.GRAY));
            return;
        }
        var inventory = player.getInventory();
        var held = inventory.getItemInMainHand();
        var gear = GearComparison.read(held);
        if (gear == null) {
            player.sendMessage(Component.text("Hold one visible piece of gear or an enchanted book.", NamedTextColor.GRAY));
            return;
        }
        var id = player.getUniqueId();
        var other = active.get(partner.getUniqueId());
        if (other != null && other.gear() != null && id.equals(other.recipient())) {
            stop(partner);
            if (current(partner, other)) {
                player.sendMessage(gear.compare(other.gear()));
                partner.sendMessage(other.gear().compare(gear));
                return;
            }
        }
        // Until both choose each other, the pending comparison is visible only to its owner.
        active.put(id, new Presentation(inventory.getHeldItemSlot(), held.clone(), 0, tick + 400, null,
                partner.getUniqueId(), null, null, gear));
        player.sendMessage(controls(Component.text("Keep holding the item. Ask them to aim back and use /" + label
                + " present compare within 20s to compare durability, armor stats and enchantments. ", NamedTextColor.AQUA), label, "Status"));
    }

    private void reply(Player helper, String label) {
        stop(helper);
        var owner = !active.isEmpty() && eligible(helper) ? Sightline.sharingPartner(helper) : null;
        var request = requestFrom(owner, helper);
        if (request == null) {
            helper.sendMessage(Component.text("Aim at a nearby player requesting supplies. Both of you need visible hover labels.",
                    NamedTextColor.GRAY));
            return;
        }
        var inventory = helper.getInventory();
        var held = inventory.getItemInMainHand();
        if (held.isEmpty() || request.goalFor(held.getType()) == 0 || ItemComponents.hidesName(held)) {
            helper.sendMessage(Component.text("Hold a matching stack with a visible tooltip in your main hand.", NamedTextColor.GRAY));
            return;
        }
        var reply = new Presentation(inventory.getHeldItemSlot(), held.clone(), 0, request.until(), null,
                owner.getUniqueId(), request, null, null);
        active.put(helper.getUniqueId(), reply);
        var text = reply.offered().appendNewline().append(Component.text("Only the requester can inspect this stack. "
                + ActivityLabels.duration(request.until() - tick) + " left. No items move. ", NamedTextColor.AQUA));
        helper.sendMessage(controls(text, label, "Status"));
    }

    static List<String> itemOptions(String[] args) {
        int start = amountIndex(args);
        if (args.length <= start + 1 || !AMOUNT.matcher(args[start]).matches()) return List.of();
        if (args.length == start + 2 && args[start + 1].isEmpty()) return List.of("oak_log", "stone", "iron_ingot", "torch", "bread");
        return ItemIds.complete(args, start + 1);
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
        String title = show.gear() != null ? "Comparing" : show.recipient() == null ? "Presenting" : "Private";
        var heading = Component.text(title + " · " + ActivityLabels.duration(show.until() - tick) + " left ", NamedTextColor.AQUA);
        if (show.list() != null) return controls(heading, label, "Refresh").appendNewline().append(show.list());
        var text = controls(heading, label, "Refresh").appendNewline()
                .append(Component.text("Hotbar " + (show.slot() + 1) + " · ", NamedTextColor.GRAY))
                .append(Component.translatable(show.type(), NamedTextColor.WHITE));
        if (show.wanted() == null) text = text.append(Component.text(" × " + show.sample().getAmount(), NamedTextColor.WHITE));
        else text = text.append(Component.text(" · Empty hand", NamedTextColor.GRAY));
        if (show.replyTo() != null) return text.appendNewline().append(show.offered());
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
        if (shape.equalsIgnoreCase("frame")) {
            var frame = size.frame();
            if (frame != null) return frame;
        }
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

    private boolean current(Player owner, Presentation show) {
        if (!eligible(owner)) return false;
        if (show.recipient() != null) {
            var viewer = Bukkit.getPlayer(show.recipient());
            if (!eligible(viewer) || owner.getWorld() != viewer.getWorld()
                    || !owner.isTrackedBy(viewer) || !viewer.isTrackedBy(owner)
                    || !owner.canSee(viewer) || !viewer.canSee(owner)) return false;
            // An identical new request still needs a new reply. Check both hands before either label renders.
            if (show.replyTo() != null && (active.get(show.recipient()) != show.replyTo()
                    || !stillHeld(viewer, show.replyTo()))) return false;
        }
        return stillHeld(owner, show);
    }

    private static boolean stillHeld(Player owner, Presentation show) {
        var inventory = owner.getInventory();
        if (show.slot() != inventory.getHeldItemSlot()) return false;
        if (show.shared() != null && show.shared().modifier() != null
                && !PacketHolograms.sameStack(show.shared().modifier(), inventory.getItemInOffHand())) return false;
        var held = inventory.getItemInMainHand();
        return show.wanted() != null ? held.isEmpty() : PacketHolograms.sameStack(show.sample(), held);
    }

    @Override
    public void inspect(Player viewer, ItemStack held) {
        if (held.getType() != Material.WRITABLE_BOOK || active.isEmpty() || !eligible(viewer)
                || !viewer.getInventory().getItemInOffHand().isEmpty() || ItemComponents.hidesName(held)) return;
        var show = requestFrom(Sightline.sharingPartner(viewer), viewer);
        if (show == null) return;
        if (show.list() != null) {
            viewer.sendMessage(show.list());
            return;
        }
        var type = show.type();
        var counts = supplies(viewer, type, show.requested(), null);
        long missing = counts.requested() - counts.carried();
        var goal = RequestPlan.copyList(Map.of(type, (long) counts.requested()), "Copy goal");
        if (goal == null) return;
        var text = Component.text("Supply note · " + counts.requested() + " × ", NamedTextColor.GOLD)
                .append(Component.translatable(type)).appendNewline()
                .append(Component.text("Loose " + counts.carried() + (missing <= 0 ? " · Ready" : " · Need " + missing),
                        missing <= 0 ? NamedTextColor.GREEN : NamedTextColor.YELLOW))
                .appendSpace().append(goal);
        if (missing > 0 && counts.carried() > 0) {
            var rest = RequestPlan.copyList(Map.of(type, missing), "Copy missing");
            if (rest != null) text = text.appendSpace().append(rest);
        }
        viewer.sendMessage(text);
    }

    Component check(Player viewer, String label, boolean packed) {
        if (!eligible(viewer) || !HologramGroup.ACTIVITY.visibleTo(viewer)) {
            return Component.text("You must be visible with hover and activity labels enabled to check a request.",
                    NamedTextColor.GRAY);
        }
        var show = active.isEmpty() ? null : requestFrom(Sightline.sharingPartner(viewer), viewer);
        if (show == null) {
            return Component.text("Aim within five blocks at someone requesting supplies or sharing a list with you.",
                    NamedTextColor.GRAY);
        }
        // Share only the original goals. A helper's shortages never become a request or a public draft.
        var goals = show.shared() == null ? Map.of(show.type(), (long) show.requested()) : show.shared().goals();
        return new RequestPlan(packed, false).supplies(viewer.getInventory(), label, goals);
    }

    // Only search for explicitly shared materials. Never pass along the offered stack or the source book.
    Request request(Player viewer) {
        if (active.isEmpty() || viewer.isDead() || !HologramGroup.HOVER.visibleTo(viewer)) return null;
        var show = requestFrom(Sightline.entity(viewer, Player.class, 5), viewer);
        if (show == null) return null;
        var search = show.shared() == null ? ShelfSearch.request(show.type()) : ShelfSearch.requests(show.shared().goals().keySet());
        return new Request(search, show.requested());
    }

    private Presentation requestFrom(Player owner, Player viewer) {
        if (owner == null) return null;
        var show = offer(owner, viewer);
        if (show == null) return null;
        if (show.requested() == 0 && (show.shared() == null || !HologramGroup.ACTIVITY.visibleTo(viewer))) return null;
        if (!current(owner, show)) {
            stop(owner);
            return null;
        }
        return show;
    }

    Presentation offer(Player owner, Player viewer) {
        if (active.isEmpty() || owner == viewer) return null;
        var show = active.get(owner.getUniqueId());
        if (show == null || show.gear() != null || show.recipient() != null && !show.recipient().equals(viewer.getUniqueId())) return null;
        return owner.canSee(viewer) ? show : null;
    }

    // Only the viewer sees their own count. Compare the material, never a presenter's private metadata.
    Supplies supplies(Player viewer, Material type, int requested, Supplies previous) {
        if (requested == 0) return null;
        if (previous != null && previous.requested() == requested && tick % 10 != 0) return previous;
        return new Supplies(requested, MatchingStacks.visible(viewer.getInventory(), type));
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
