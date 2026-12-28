package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Beacon;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Plan a pyramid from carried base blocks without surveying the terrain. */
record BeaconPlanning(ActivityLabels labels) implements SneakInspections.Tool {
    // Cumulative cost of the 3, 5, 7 and 9 block squares.
    private static final int[] COST = {0, 9, 34, 83, 164};

    @Override
    public void inspect(Player player, ItemStack held) {
        boolean placing = held.getType() == Material.BEACON;
        if (placing ? ItemComponents.hidesName(held) : !ItemComponents.beaconBase(held)) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null || placing && hit.getHitBlockFace() != BlockFace.UP) return;
        var target = hit.getHitBlock();
        var text = placing ? pyramid(player, target) : upgrade(player, target);
        if (text != null) labels.showInspection(player, Sightline.label(eye, hit), text);
    }

    private static Component pyramid(Player player, Block floor) {
        var inventory = player.getInventory();
        var other = inventory.getItemInOffHand();
        long have = carried(inventory.getStorageContents(), other);
        int tier = tier(have, other.getType() == Material.PAPER ? other.getAmount() : 0);
        // The beacon itself occupies one more block above the layers.
        long overflow = (long) floor.getY() + tier + 2 - floor.getWorld().getMaxHeight();
        if (overflow > 0) {
            return Component.text("Tier " + tier + " · Lower the floor by " + overflow, NamedTextColor.GOLD);
        }
        return preview(player, floor.getLocation(), tier, false, have);
    }

    private static Component upgrade(Player player, Block target) {
        if (target.getType() != Material.BEACON || !(target.getState(false) instanceof Beacon beacon)
                || beacon.isLocked()) return null;
        int current = beacon.getTier();
        if (current < 0 || current > 4) return null;
        if (current == 4) return Component.text("Tier 4 · Maximum tier", NamedTextColor.GREEN);
        int next = current + 1;
        long shortfall = (long) target.getWorld().getMinHeight() - target.getY() + next;
        if (shortfall > 0) {
            return Component.text("Tier " + next + " · Raise the beacon by " + shortfall, NamedTextColor.GOLD);
        }
        var inventory = player.getInventory();
        long have = carried(inventory.getStorageContents(), inventory.getItemInOffHand());
        // Use the reported tier only. Never probe for missing or hidden blocks under the beacon.
        return preview(player, target.getLocation().subtract(0, next, 0), next, true, have);
    }

    private static Component preview(Player player, Location base, int tier, boolean upgrade, long have) {
        int side = 2 * tier + 1;
        int cost = upgrade ? side * side : COST[tier];
        BlockOutline.draw(player, base.add(-tier, 1.05, -tier), side, 0, side);
        String size = side + " × " + side + (upgrade ? " full layer" : " base");
        return Component.text("Tier " + tier + " · " + size, NamedTextColor.AQUA)
                .appendNewline().append(Component.text(cost + " blocks · Have " + have, NamedTextColor.WHITE))
                .appendNewline().append(supply(cost, have));
    }

    static int tier(long have, int sheets) {
        if (sheets > 0) return Math.min(4, sheets);
        int tier = 1;
        while (tier < 4 && have >= COST[tier + 1]) tier++;
        return tier;
    }

    private static long carried(ItemStack[] storage, ItemStack other) {
        long have = ItemComponents.beaconBase(other) ? other.getAmount() : 0;
        for (var stack : storage) {
            if (stack != null && ItemComponents.beaconBase(stack)) have += stack.getAmount();
        }
        return have;
    }

    private static Component supply(int cost, long have) {
        return have >= cost ? Component.text("Materials ready", NamedTextColor.GREEN)
                : Component.text("Need " + (cost - have) + " more", NamedTextColor.GOLD);
    }
}
