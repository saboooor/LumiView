package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.CopperGolem;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.DoubleChestInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** Explain a golem's public state and visible load without querying its AI or opening storage. */
final class GolemSorting implements SneakInspections.Tool, Listener {
    private static final int LOAD = 16;
    private static final Component PICKUP = Component.text("Pickup chest · Up to " + LOAD + " items per trip", NamedTextColor.GOLD);
    private static final Component DELIVERY = Component.text("Drop-off chest · Empty or matching material", NamedTextColor.AQUA);

    @Override
    public void inspect(Player player, ItemStack held) {
        if (held.getType() != Material.COPPER_INGOT) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.trace(player, eye, 6, CopperGolem.class);
        if (hit == null) return;
        if (hit.getHitEntity() instanceof CopperGolem golem) {
            if (MobLabels.visiblePoint(player, golem, eye) == null) return;
            player.sendActionBar(status(golem, player.getInventory().getItemInOffHand()));
        } else if (hit.getHitBlock() != null) {
            Material type = hit.getHitBlock().getType();
            if (ItemComponents.copperChest(type)) player.sendActionBar(PICKUP);
            else if (destination(type)) player.sendActionBar(DELIVERY);
        }
    }

    static boolean destination(Material type) {
        return type == Material.CHEST || type == Material.TRAPPED_CHEST;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        if (event.getReason() != InventoryCloseEvent.Reason.PLAYER || !(event.getPlayer() instanceof Player player)) return;
        var inventory = event.getInventory();
        if (inventory.getSize() != 27 && !(inventory instanceof DoubleChestInventory)) return;
        var ingot = player.getInventory().getItemInOffHand();
        if (ingot.getType() != Material.COPPER_INGOT || player.getGameMode() == GameMode.SPECTATOR
                || ItemComponents.hidesName(ingot)) return;
        // A double chest can straddle a chunk boundary. Check each half before resolving holders.
        var first = inventory;
        if (inventory instanceof DoubleChestInventory pair) {
            var second = pair.getRightSide().getLocation();
            if (second == null || !ActivityLabels.canInspect(player, second)) return;
            first = pair.getLeftSide();
        }
        var site = first.getLocation();
        if (site == null || !ActivityLabels.canInspect(player, site)) return;
        Material type = site.getBlock().getType();
        boolean source = ItemComponents.copperChest(type);
        if ((!source && !destination(type)) || !InventoryVisibility.isPublicStorage(inventory)) return;
        var text = source ? pickup(inventory) : delivery(inventory, player.getInventory().getItemInMainHand());
        if (text != null) player.sendActionBar(text);
    }

    static Component pickup(Inventory chest) {
        Component next = null;
        long trips = 0;
        // One trip takes from the first nonempty slot, even when another stack would fit.
        for (int i = 0, size = chest.getSize(); i < size; i++) {
            var item = chest.getItem(i);
            if (item == null || item.isEmpty()) continue;
            if (ItemComponents.hidesName(item)) return next;
            int count = item.getAmount();
            if (next == null) {
                next = Component.text("Pickup · Slot " + (i + 1) + " · ", NamedTextColor.GOLD)
                        .append(NoteItems.amount(item, Math.min(LOAD, count)));
            }
            trips += Math.ceilDiv(count, LOAD);
        }
        if (next == null) return Component.text("Pickup chest · Empty", NamedTextColor.GRAY);
        return next.append(Component.text(" · " + trips + (trips == 1 ? " load total" : " loads total"), NamedTextColor.AQUA));
    }

    static Component delivery(Inventory chest, ItemStack sample) {
        if (!NoteItems.visible(sample)) return null;
        int load = Math.min(LOAD, sample.getAmount());
        int remaining = load, first = 0;
        boolean occupied = false, matches = false;
        for (int i = 0, size = chest.getSize(); i < size; i++) {
            var item = chest.getItem(i);
            // The first gap takes the rest, even if a matching partial stack comes later.
            int count = 0, moved = remaining;
            if (item != null && !item.isEmpty()) {
                if (ItemComponents.hidesName(item)) return null;
                occupied = true;
                if (item.getType() != sample.getType()) continue;
                matches = true;
                if (remaining == 0 || !item.isSimilar(sample)) continue;
                count = item.getAmount();
                moved = Math.min(remaining, item.getMaxStackSize() - count);
            }
            if (moved <= 0) continue;
            if (count + moved > chest.getMaxStackSize()) return null;
            if (first == 0) first = i + 1;
            remaining -= moved;
        }
        if (occupied && !matches) return Component.text("Drop-off · Needs matching material", NamedTextColor.YELLOW);
        if (remaining == load) return Component.text("Drop-off · Material matches but no room", NamedTextColor.YELLOW);
        return Component.text("Drop-off · Room for " + (load - remaining) + "/" + load + " · First slot " + first,
                remaining == 0 ? NamedTextColor.GREEN : NamedTextColor.GOLD);
    }

    static Component status(CopperGolem golem, ItemStack sample) {
        var cargo = golem.getEquipment().getItemInMainHand();
        var line = switch (golem.getGolemState()) {
            case IDLE -> Component.text(cargo.isEmpty() ? "Empty hands" : "Carrying", NamedTextColor.AQUA);
            case GETTING_ITEM -> Component.text("Picking up", NamedTextColor.GREEN);
            case GETTING_NO_ITEM -> Component.text("No pickup", NamedTextColor.YELLOW);
            case DROPPING_ITEM -> Component.text("Dropping off", NamedTextColor.GREEN);
            case DROPPING_NO_ITEM -> Component.text("No drop-off", NamedTextColor.YELLOW);
        };
        if (!NoteItems.visible(cargo)) return line;
        var load = line.append(Component.text(" · ", NamedTextColor.GRAY)).append(NoteItems.amount(cargo));
        if (!NoteItems.visible(sample)) return load;
        // Chest selection matches the material. Differences like custom names only affect stacking.
        return load.append(sample.getType() == cargo.getType()
                ? Component.text(" · Matching material", NamedTextColor.GREEN)
                : Component.text(" · Different material", NamedTextColor.YELLOW));
    }
}
