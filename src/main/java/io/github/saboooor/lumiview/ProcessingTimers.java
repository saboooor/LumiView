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

/** A private, point-in-time reading of a cooking or brewing block. */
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
        boolean batch = (state instanceof Furnace || state instanceof BrewingStand)
                && player.getInventory().getItemInOffHand().getType() == Material.PAPER;
        Component reading = switch (state) {
            case Furnace furnace when InventoryVisibility.canDisplay(furnace) -> cookingTime(furnace, batch);
            case BrewingStand stand when InventoryVisibility.canDisplay(stand) -> brewingTime(stand, player, batch);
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
        var load = batch ? batch(furnace, burn, elapsed, total) : null;
        if (load == null) return result;
        return result.appendNewline().append(Component.text(
                        "Batch · " + load.count() + " in " + ActivityLabels.duration(load.remaining()), NamedTextColor.WHITE))
                .appendNewline().append(Component.text("This burn · " + load.covered() + "/" + load.count(),
                        load.covered() == load.count() ? NamedTextColor.GREEN : NamedTextColor.YELLOW));
    }

    record Batch(int count, long remaining, long covered, long extraTicks) {}

    static Batch batch(Furnace furnace) {
        return batch(furnace, furnace.getBurnTime(), furnace.getCookTime(), furnace.getCookTimeTotal());
    }

    private static Batch batch(Furnace furnace, int burn, int elapsed, int total) {
        if (burn <= 0 || elapsed <= 0 || elapsed >= total) return null;
        var input = furnace.getSnapshotInventory().getSmelting();
        if (input == null || input.isEmpty() || ItemComponents.hidesName(input)) return null;
        int count = input.getAmount();
        long remaining = (long) total * count - elapsed;
        // The furnace decrements its burn timer before it advances the recipe on the next tick.
        int usable = burn - 1;
        return new Batch(count, remaining, Math.min(count, ((long) elapsed + usable) / total), Math.max(0, remaining - usable));
    }

    private static Component brewingTime(BrewingStand stand, Player player, boolean batch) {
        int ticks = stand.getBrewingTime();
        var slots = batch ? BrewingPlan.batch(player.getServer(), stand.getSnapshotInventory()) : null;
        if (ticks <= 0 && slots == null) return null;
        String time = ticks <= 0 ? "Idle" : "Brewing · " + ActivityLabels.duration(ticks);
        var timer = Component.text(time + "\nFuel · " + stand.getFuelLevel(), NamedTextColor.LIGHT_PURPLE);
        return slots == null ? timer : timer.appendNewline().append(slots);
    }
}
