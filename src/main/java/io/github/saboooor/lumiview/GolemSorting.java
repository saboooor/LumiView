package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.CopperGolem;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Explain a golem's public state and visible load without querying its AI or opening storage. */
final class GolemSorting implements SneakInspections.Tool {
    private static final int LOAD = 16;
    private static final Component PICKUP = Component.text("Pickup chest · Up to " + LOAD + " items per trip", NamedTextColor.GOLD);
    private static final Component DELIVERY = Component.text("Drop-off chest · Empty or matching material", NamedTextColor.AQUA);

    @Override
    public void inspect(Player player, ItemStack held) {
        if (held.getType() != Material.COPPER_INGOT) return;
        var hit = Sightline.trace(player, player.getEyeLocation(), 6, CopperGolem.class);
        if (hit == null) return;
        if (hit.getHitEntity() instanceof CopperGolem golem) {
            if (MobLabels.visiblePoint(player, golem) == null) return;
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
