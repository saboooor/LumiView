package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;

/** Preview a material repair without opening a menu or consuming either item. */
record RepairEstimates(ActivityLabels labels, boolean anvils, boolean animals) implements Listener {
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        var player = event.getPlayer();
        if (!event.isSneaking() || player.isDead() || player.hasActiveItem() || !HologramGroup.ACTIVITY.visibleTo(player)) return;
        var inventory = player.getInventory();
        ItemStack gear = inventory.getItemInMainHand();
        if (animals && gear.getType() == Material.ARMADILLO_SCUTE) {
            previewArmor(player, gear);
            return;
        }
        if (!anvils || gear.isEmpty()) return;
        ItemStack material = inventory.getItemInOffHand();
        if (material.isEmpty() || !gear.isRepairableBy(material)) return;

        var hit = Sightline.block(player, player.getEyeLocation(), 6);
        if (hit == null) return;
        var block = hit.getHitBlock();
        Material type = block.getType();
        if (type != Material.ANVIL && type != Material.CHIPPED_ANVIL && type != Material.DAMAGED_ANVIL) return;
        Location base = block.getLocation();
        if (!ActivityLabels.canInspect(player, base) || PacketHolograms.tooltipItem(material) == null) return;
        Component estimate = estimate(gear, material.getAmount(), false);
        if (estimate != null) labels.showPrivateText(player, base.add(.5, 1.15, .5), estimate, 60);
    }

    private void previewArmor(Player player, ItemStack scutes) {
        if (PacketHolograms.tooltipItem(scutes) == null) return;
        Wolf wolf = MobLabels.aimedAt(player, Wolf.class);
        if (wolf == null || !wolf.isTamed() || !player.getUniqueId().equals(wolf.getOwnerUniqueId())) return;
        Location point = MobLabels.visiblePoint(player, wolf);
        if (point == null) return;
        ItemStack armor = wolf.getEquipment().getItem(EquipmentSlot.BODY);
        if (armor.getType() != Material.WOLF_ARMOR || !armor.isRepairableBy(scutes)) return;
        Component text = estimate(armor, scutes.getAmount(), true);
        if (text == null) return;
        if (!wolf.isSitting()) {
            text = text.append(Component.newline()).append(Component.text("Have your wolf sit to repair", NamedTextColor.GRAY));
        }
        labels.showInspection(player, point, text);
    }

    static Damageable repairTarget(ItemStack gear) {
        if (!(gear.getItemMeta() instanceof Damageable meta) || !meta.hasDamage()
                || meta.isHideTooltip() || meta.isUnbreakable() || HoverLabels.durability(gear, null) == null) return null;
        return meta;
    }

    static Component estimate(ItemStack gear, int available, boolean worn) {
        Damageable meta = repairTarget(gear);
        if (meta == null) return null;
        int maximum = meta.hasMaxDamage() ? meta.getMaxDamage() : gear.getType().getMaxDurability();
        int damage = meta.getDamage();
        // Wolves repair worn armor by an eighth (float in vanilla), anvils by a quarter.
        int perPiece = worn ? (int) (maximum * .125f) : maximum / 4;
        if (perPiece <= 0 || damage <= 0 || damage > maximum || available <= 0) return null;
        int needed = Math.ceilDiv(damage, perPiece);
        int before = maximum - damage;
        int after = available >= needed ? maximum : before + perPiece * available;
        return Component.text("Durability · " + before + " → " + after + "/" + maximum, NamedTextColor.AQUA)
                .append(Component.newline()).append(Component.text(needed + " needed · " + available + " held",
                        available >= needed ? NamedTextColor.GREEN : NamedTextColor.GOLD));
    }
}
