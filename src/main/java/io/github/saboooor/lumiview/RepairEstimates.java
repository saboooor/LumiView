package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Preview durability changes without opening a menu or consuming either item. */
record RepairEstimates(ActivityLabels labels, boolean anvils, boolean animals) implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack gear) {
        if (animals && gear.getType() == Material.ARMADILLO_SCUTE) {
            previewArmor(player, gear);
            return;
        }
        if (!anvils) return;
        ItemStack material = player.getInventory().getItemInOffHand();
        if (material.isEmpty()) return;
        boolean repair = gear.isRepairableBy(material);
        if (!repair && (gear.getType() != material.getType() || gear.getAmount() != 1 || material.getAmount() != 1
                || !ItemComponents.anvilPair(gear, material))) return;

        var hit = Sightline.block(player, player.getEyeLocation(), 6);
        if (hit == null) return;
        var block = hit.getHitBlock();
        Material type = block.getType();
        if (type != Material.ANVIL && type != Material.CHIPPED_ANVIL && type != Material.DAMAGED_ANVIL) return;
        Location base = block.getLocation();
        if (!ActivityLabels.canInspect(player, base) || ItemComponents.hidesName(material)) return;
        Component estimate = repair ? estimate(gear, material.getAmount(), false) : combine(gear, material);
        if (estimate != null) labels.showPrivateText(player, base.add(.5, 1.15, .5), estimate, 60);
    }

    private void previewArmor(Player player, ItemStack scutes) {
        if (ItemComponents.hidesName(scutes)) return;
        Wolf wolf = Sightline.entity(player, Wolf.class, 6);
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

    static Component combine(ItemStack gear, ItemStack donor) {
        var first = ItemComponents.wear(gear);
        var second = ItemComponents.wear(donor);
        if (first == null || second == null) return null;
        int maximum = first.maximum();
        // Vanilla computes the bonus with integer multiplication. Skip custom values that would overflow.
        if (maximum > Integer.MAX_VALUE / 12) return null;
        int bonus = maximum * 12 / 100;
        long total = (long) first.remaining() + second.remaining() + bonus;
        if (total > Integer.MAX_VALUE || total <= first.remaining()) return null;
        int after = Math.min((int) total, maximum);
        String detail = first.remaining() + " + " + second.remaining() + " + " + bonus + " bonus";
        if (total > maximum) detail += " · " + (total - maximum) + " excess";
        return Component.text("Anvil · " + after + "/" + maximum + " durability", NamedTextColor.AQUA)
                .appendNewline().append(Component.text(detail, NamedTextColor.GOLD));
    }

    static Component estimate(ItemStack gear, int available, boolean worn) {
        var wear = ItemComponents.wear(gear);
        if (wear == null) return null;
        int maximum = wear.maximum();
        // Wolves repair worn armor by an eighth (float in vanilla), anvils by a quarter.
        int perPiece = worn ? (int) (maximum * .125f) : maximum / 4;
        if (perPiece <= 0 || available <= 0) return null;
        int needed = Math.ceilDiv(wear.damage(), perPiece);
        int before = wear.remaining();
        int after = available >= needed ? maximum : before + perPiece * available;
        return Component.text("Durability · " + before + " → " + after + "/" + maximum, NamedTextColor.AQUA)
                .append(Component.newline()).append(Component.text(needed + " needed · " + available + " held",
                        available >= needed ? NamedTextColor.GREEN : NamedTextColor.GOLD));
    }
}
