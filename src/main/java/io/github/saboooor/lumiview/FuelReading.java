package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Furnace;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Compare the offhand stack at a furnace without placing or consuming any fuel. */
record FuelReading(ActivityLabels labels) implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack held) {
        if (held.getType() != Material.CLOCK || player.getGameMode() == GameMode.SPECTATOR) return;
        var sample = player.getInventory().getItemInOffHand();
        if (!ItemComponents.fuelSample(sample)) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.trace(player, eye, 6, LivingEntity.class);
        if (hit == null || hit.getHitBlock() == null) return;
        var block = hit.getHitBlock();
        Material type = block.getType();
        if (type != Material.FURNACE && type != Material.SMOKER && type != Material.BLAST_FURNACE) return;
        if (!ActivityLabels.canInspect(player, block.getLocation())
                || !(block.getState(false) instanceof Furnace furnace) || !InventoryVisibility.canDisplay(furnace)) return;
        int ticks = ticksPerItem(type, ItemComponents.burnDuration(sample));
        if (ticks <= 0) return;
        int standard = type == Material.FURNACE ? 200 : 100;
        int count = sample.getAmount();
        Component text = reading(count, ticks, standard);
        var batch = ProcessingTimers.batch(furnace);
        if (batch != null) text = text.appendNewline().append(requirements(batch, ticks, count));
        labels.showPrivateText(player, Sightline.label(eye, hit), text, 100);
    }

    // Fast cooking rounds down each piece separately, before counting the stack.
    static int ticksPerItem(Material type, int duration) {
        return type == Material.FURNACE ? duration : duration / 2;
    }

    static Component reading(int count, int ticks, int standard) {
        long burn = (long) count * ticks;
        long extra = burn % standard;
        String spare = extra == 0 ? "" : " + " + extra + (extra == 1 ? " tick" : " ticks");
        return Component.text("Fuel × " + count + " · " + ActivityLabels.duration(burn), NamedTextColor.GOLD)
                .appendNewline().append(Component.text("Standard cooks · " + burn / standard + spare, NamedTextColor.AQUA));
    }

    static Component requirements(ProcessingTimers.Batch batch, int ticks, int count) {
        long needed = Math.ceilDiv(batch.extraTicks(), ticks);
        String summary = "Batch × " + batch.count() + " · " + (needed == 0 ? "Current burn covers all" : "Needs " + needed + " fuel");
        if (needed <= count) return Component.text(summary, NamedTextColor.GREEN);
        return Component.text(summary + "\nOffhand short by " + (needed - count), NamedTextColor.YELLOW);
    }
}
