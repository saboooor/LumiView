package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;

/** Private comparator reading for a real container the player just closed. */
final class ContainerSignal implements Listener {
    static boolean supports(Material type) {
        return switch (type) {
            case CHEST, TRAPPED_CHEST, BARREL, HOPPER, DROPPER, DISPENSER, FURNACE, BLAST_FURNACE, SMOKER,
                    BREWING_STAND -> true;
            default -> CarriedStorage.shulker(type) || ItemComponents.copperChest(type);
        };
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        if (event.getReason() != InventoryCloseEvent.Reason.PLAYER || !(event.getPlayer() instanceof Player player)) return;
        var comparator = player.getInventory().getItemInOffHand();
        if (comparator.getType() != Material.COMPARATOR || player.getGameMode() == GameMode.SPECTATOR
                || !NoteItems.visible(comparator)) return;
        var inventory = event.getInventory();
        var type = InventoryVisibility.nearbyType(player, inventory);
        Component reading;
        if (type == Material.CRAFTER) {
            reading = crafter(inventory);
        } else {
            if (type == null || !supports(type) || !InventoryVisibility.isPublicStorage(inventory)) return;
            reading = fullness(inventory);
        }
        if (reading != null) player.sendActionBar(reading);
    }

    static Component crafter(Inventory inventory) {
        var crafter = WorkstationLabels.publicCrafter(inventory);
        if (crafter == null) return null;
        // Paper can expose a tenth menu slot for the result. Only the input grid contributes.
        int filled = 0, disabled = 0;
        for (int i = 0; i < 9; i++) {
            var item = inventory.getItem(i);
            if (item != null && !item.isEmpty()) {
                if (ItemComponents.hidesName(item)) return null;
                filled++;
            } else if (crafter.isSlotDisabled(i)) {
                disabled++;
            }
        }
        return Component.text("Comparator · " + (filled + disabled) + "/15 · " + filled + " occupied · "
                + disabled + " disabled", NamedTextColor.RED);
    }

    static Component fullness(Inventory inventory) {
        var contents = inventory.getContents();
        int maximum = inventory.getMaxStackSize();
        if (contents.length == 0 || contents.length != inventory.getSize() || maximum <= 0) return null;
        // Match the server's slot order and float arithmetic at signal boundaries.
        float filled = 0;
        int slots = 0;
        for (var item : contents) {
            if (item == null || item.isEmpty()) continue;
            int limit = Math.min(maximum, item.getMaxStackSize());
            if (limit <= 0 || ItemComponents.hidesName(item)) return null;
            filled += (float) item.getAmount() / limit;
            slots++;
        }
        int signal = slots == 0 ? 0 : 1 + (int) (filled / contents.length * 14);
        return Component.text("Comparator · " + signal + "/15 · Slots " + slots + "/" + contents.length, NamedTextColor.RED);
    }
}
