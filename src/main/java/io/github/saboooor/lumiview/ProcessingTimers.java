package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BrewingStand;
import org.bukkit.block.Campfire;
import org.bukkit.block.Furnace;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

/** A private, point-in-time reading of an active cooking or brewing block. */
record ProcessingTimers(LumiViewPlugin plugin, ActivityLabels labels, boolean furnaces, boolean brewing) implements Listener {
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInspect(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
                || event.getMaterial() != Material.CLOCK || event.useInteractedBlock() == Event.Result.DENY
                || event.useItemInHand() == Event.Result.DENY || plugin.isContainerCheck(event)) return;
        Player player = event.getPlayer();
        Block block = event.getClickedBlock();
        if (block == null || !player.isSneaking()) return;
        boolean enabled = switch (block.getType()) {
            case FURNACE, BLAST_FURNACE, SMOKER -> furnaces;
            case BREWING_STAND -> brewing;
            case CAMPFIRE, SOUL_CAMPFIRE -> true;
            default -> false;
        };
        if (!enabled) return;
        Location base = block.getLocation();
        if (!ActivityLabels.canInspect(player, base)) return;
        var state = block.getState(false);
        boolean batch = state instanceof Furnace && player.getInventory().getItemInOffHand().getType() == Material.PAPER;
        Component reading = switch (state) {
            case Furnace furnace when InventoryVisibility.canDisplay(furnace) -> cookingTime(furnace, batch);
            case BrewingStand stand when InventoryVisibility.canDisplay(stand) -> brewingTime(stand);
            case Campfire fire -> CampfireCooking.details(fire);
            default -> null;
        };
        if (reading != null) labels.showPrivateText(player, base.add(.5, 1.25, .5), reading, batch ? 100 : 40);
    }

    static Component cookingTime(Furnace furnace, boolean batch) {
        int burn = furnace.getBurnTime();
        if (burn <= 0) return null; // Progress can run backwards after the fire goes out.
        int elapsed = furnace.getCookTime(), total = furnace.getCookTimeTotal();
        boolean active = elapsed > 0 && elapsed < total;
        String next = active ? "Cooking · " + ActivityLabels.duration(total - elapsed) + "\n" : "";
        Component result = Component.text(next + "Burn · " + ActivityLabels.duration(burn), NamedTextColor.GOLD);
        if (!batch || !active) return result;
        var input = furnace.getSnapshotInventory().getSmelting();
        if (input == null || input.isEmpty() || ItemComponents.hidesName(input)) return result;
        int count = input.getAmount();
        long remaining = (long) total * count - elapsed;
        // The furnace decrements its burn timer before it advances the recipe on the next tick.
        long covered = Math.min(count, (elapsed + (long) burn - 1) / total);
        return result.appendNewline().append(Component.text("Batch · " + count + " in " + ActivityLabels.duration(remaining),
                        NamedTextColor.WHITE))
                .appendNewline().append(Component.text("This burn · " + covered + "/" + count,
                        covered == count ? NamedTextColor.GREEN : NamedTextColor.YELLOW));
    }

    private static Component brewingTime(BrewingStand stand) {
        int ticks = stand.getBrewingTime();
        if (ticks <= 0) return null;
        return Component.text("Brewing · " + ActivityLabels.duration(ticks) + "\nFuel · " + stand.getFuelLevel(),
                NamedTextColor.LIGHT_PURPLE);
    }
}
