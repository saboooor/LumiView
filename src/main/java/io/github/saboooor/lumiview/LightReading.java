package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Sample the space just outside a surface, including partial blocks such as slabs. */
record LightReading(ActivityLabels labels) implements SneakInspections.Tool {
    static boolean isTorch(Material type) {
        return type == Material.TORCH || type == Material.SOUL_TORCH || type == Material.COPPER_TORCH;
    }

    @Override
    public void inspect(Player player, ItemStack held) {
        if (!isTorch(held.getType())) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null) return;
        var world = eye.getWorld();
        var sample = hit.getHitPosition().toLocation(world).add(hit.getHitBlockFace().getDirection().multiply(.001));
        if (sample.getBlockY() < world.getMinHeight() || sample.getBlockY() >= world.getMaxHeight()
                || !sample.isChunkLoaded() || !player.isChunkSent(Chunk.getChunkKey(sample))) return;

        var block = sample.getBlock();
        Component reading = Component.text("Light now · " + block.getLightLevel() + "/15", NamedTextColor.GOLD)
                .append(Component.newline()).append(Component.text("Block " + block.getLightFromBlocks()
                        + " · Sky " + block.getLightFromSky(), NamedTextColor.WHITE));
        labels.showInspection(player, Sightline.label(eye, hit), reading);
    }
}
