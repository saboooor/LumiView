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
import org.bukkit.inventory.ItemStack;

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
            // Furnaces and brewing stands have recipe-specific input rules.
            var sample = switch (type) {
                case FURNACE, BLAST_FURNACE, SMOKER, BREWING_STAND -> null;
                default -> player.getInventory().getItemInMainHand();
            };
            if (sample != null && CarriedStorage.shulker(type) && CarriedStorage.shulker(sample.getType())) sample = null;
            reading = fullness(inventory, sample);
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

    static Component fullness(Inventory inventory, ItemStack sample) {
        var contents = inventory.getContents();
        int maximum = inventory.getMaxStackSize();
        if (contents.length == 0 || contents.length != inventory.getSize() || maximum <= 0) return null;
        var weights = new float[contents.length];
        int slots = 0;
        for (int i = 0; i < contents.length; i++) {
            var item = contents[i];
            if (item == null || item.isEmpty()) continue;
            int limit = Math.min(maximum, item.getMaxStackSize());
            if (limit <= 0 || ItemComponents.hidesName(item)) return null;
            weights[i] = (float) item.getAmount() / limit;
            slots++;
        }
        int power = signal(weights);
        var text = Component.text("Comparator · " + power + "/15 · Slots " + slots + "/" + contents.length, NamedTextColor.RED);
        if (power >= 15 || !NoteItems.visible(sample)) return text;
        int limit = Math.min(maximum, sample.getMaxStackSize());
        return limit <= 0 ? text : text.append(next(contents, weights, sample, limit, power));
    }

    // Recompute in slot order. Adding to an already rounded sum can miss a threshold.
    private static int signal(float[] weights) {
        float filled = 0;
        for (float weight : weights) filled += weight;
        return filled == 0 ? 0 : 1 + (int) (filled / weights.length * 14);
    }

    private static Component next(ItemStack[] items, float[] weights, ItemStack sample, int limit, int power) {
        int added = 0;
        // Fill compatible stacks first, then gaps. Change only the local slot fractions.
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < items.length; i++) {
                var item = items[i];
                boolean empty = item == null || item.isEmpty();
                if (empty != (pass == 1)) continue;
                int count = empty ? 0 : item.getAmount();
                if (count >= limit || !empty && !sample.isSimilar(item)) continue;
                weights[i] = 1;
                if (signal(weights) <= power) {
                    added += limit - count;
                    continue;
                }
                int low = count + 1, high = limit;
                while (low < high) {
                    int mid = (low + high) / 2;
                    weights[i] = (float) mid / limit;
                    if (signal(weights) > power) high = mid;
                    else low = mid + 1;
                }
                weights[i] = (float) low / limit;
                int needed = added + low - count;
                return Component.text(" · Add " + needed + " → " + signal(weights) + "/15",
                        needed <= sample.getAmount() ? NamedTextColor.GREEN : NamedTextColor.YELLOW);
            }
        }
        return Component.text(" · No rise", NamedTextColor.GRAY);
    }
}
