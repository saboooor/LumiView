package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;

/** Preview a material repair without opening the anvil or attempting to use either item. */
record AnvilEstimate(ActivityLabels labels) implements Listener {
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        var player = event.getPlayer();
        if (!event.isSneaking() || player.isDead() || !HologramGroup.ACTIVITY.visibleTo(player)) return;
        var inventory = player.getInventory();
        ItemStack material = inventory.getItemInOffHand();
        if (material.isEmpty()) return;
        ItemStack gear = inventory.getItemInMainHand();
        if (gear.isEmpty() || !gear.isRepairableBy(material)) return;

        var hit = Sightline.block(player, player.getEyeLocation(), 6);
        if (hit == null) return;
        var block = hit.getHitBlock();
        Material type = block.getType();
        if (type != Material.ANVIL && type != Material.CHIPPED_ANVIL && type != Material.DAMAGED_ANVIL) return;
        Location base = block.getLocation();
        if (!ActivityLabels.canInspect(player, base) || PacketHolograms.tooltipItem(material) == null) return;
        Component estimate = estimate(gear, material.getAmount());
        if (estimate != null) labels.showPrivateText(player, base.add(.5, 1.15, .5), estimate, 60);
    }

    static Damageable repairTarget(ItemStack gear) {
        if (!(gear.getItemMeta() instanceof Damageable meta) || !meta.hasDamage()
                || meta.isHideTooltip() || meta.isUnbreakable() || HoverLabels.durability(gear, null) == null) return null;
        return meta;
    }

    static Component estimate(ItemStack gear, int available) {
        Damageable meta = repairTarget(gear);
        if (meta == null) return null;
        int maximum = meta.hasMaxDamage() ? meta.getMaxDamage() : gear.getType().getMaxDurability();
        int damage = meta.getDamage();
        // Vanilla rounds down per material, so even four pieces may leave some damage.
        int perPiece = maximum / 4;
        if (perPiece <= 0 || damage <= 0 || damage > maximum || available <= 0) return null;
        int needed = Math.ceilDiv(damage, perPiece);
        int before = maximum - damage;
        int after = available >= needed ? maximum : before + perPiece * available;
        return Component.text("Durability · " + before + " → " + after + "/" + maximum, NamedTextColor.AQUA)
                .append(Component.newline()).append(Component.text(needed + " needed · " + available + " held",
                        available >= needed ? NamedTextColor.GREEN : NamedTextColor.GOLD));
    }
}
