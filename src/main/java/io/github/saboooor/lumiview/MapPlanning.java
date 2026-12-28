package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameRules;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Preview the grid of a new map without allocating a map ID or requesting any terrain. */
record MapPlanning(ActivityLabels labels) implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack held) {
        if (held.getType() != Material.MAP || ItemComponents.hidesName(held)) return;
        ItemStack paper = player.getInventory().getItemInOffHand();
        if (!paper.isEmpty() && paper.getType() != Material.PAPER) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null || !Boolean.FALSE.equals(eye.getWorld().getGameRuleValue(GameRules.REDUCED_DEBUG_INFO))) return;
        var feet = player.getLocation();
        int scale = paper.isEmpty() ? 0 : Math.min(paper.getAmount(), 4);
        labels.showPrivateText(player, Sightline.label(eye, hit), reading(feet.getBlockX(), feet.getBlockZ(), scale), 100);
    }

    static Component reading(int x, int z, int scale) {
        int size = 128 << scale;
        // Every vanilla zoom level starts its grid at -64. Count the first block in the adjacent map.
        int dx = Math.floorMod(x + 64L, size), dz = Math.floorMod(z + 64L, size);
        long centerX = (long) x - dx + size / 2, centerZ = (long) z - dz + size / 2;
        return Component.text("Map " + scale + "/4 · " + size + " × " + size, NamedTextColor.AQUA)
                .appendNewline().append(Component.text("Center X " + centerX + " · Z " + centerZ, NamedTextColor.WHITE))
                .appendNewline().append(Component.text("Blocks to next map", NamedTextColor.GOLD))
                .appendNewline().append(Component.text("N " + (dz + 1) + " · E " + (size - dx)
                        + " · S " + (size - dz) + " · W " + (dx + 1), NamedTextColor.GREEN));
    }
}
