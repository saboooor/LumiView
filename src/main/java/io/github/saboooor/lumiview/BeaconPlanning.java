package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Plan a pyramid from carried base blocks without surveying the terrain. */
record BeaconPlanning(ActivityLabels labels) implements SneakInspections.Tool {
    // Cumulative cost of the 3, 5, 7 and 9 block squares.
    private static final int[] COST = {0, 9, 34, 83, 164};

    @Override
    public void inspect(Player player, ItemStack held) {
        if (held.getType() != Material.BEACON || ItemComponents.hidesName(held)) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null || hit.getHitBlockFace() != BlockFace.UP) return;
        var floor = hit.getHitBlock();
        var inventory = player.getInventory();
        var other = inventory.getItemInOffHand();
        long have = carried(inventory.getStorageContents(), other);
        int tier = tier(have, other.getType() == Material.PAPER ? other.getAmount() : 0);
        int side = 2 * tier + 1;
        // The beacon itself occupies one more block above the layers.
        long overflow = (long) floor.getY() + tier + 2 - eye.getWorld().getMaxHeight();
        var point = Sightline.label(eye, hit);
        if (overflow > 0) {
            labels.showInspection(player, point, Component.text(
                    "Tier " + tier + " · Lower the floor by " + overflow, NamedTextColor.GOLD));
            return;
        }
        BlockOutline.draw(player, floor.getLocation().add(-tier, 1.05, -tier), side, 0, side);
        Component text = Component.text("Tier " + tier + " · " + side + " × " + side + " base", NamedTextColor.AQUA)
                .appendNewline().append(Component.text(COST[tier] + " blocks · Have " + have, NamedTextColor.WHITE))
                .appendNewline().append(supply(COST[tier], have));
        labels.showInspection(player, point, text);
    }

    static int tier(long have, int sheets) {
        if (sheets > 0) return Math.min(4, sheets);
        int tier = 1;
        while (tier < 4 && have >= COST[tier + 1]) tier++;
        return tier;
    }

    static long carried(ItemStack[] storage, ItemStack other) {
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
