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
record RepairEstimates(ActivityLabels labels, boolean anvils, boolean grindstones, boolean animals, boolean smithing)
        implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack gear) {
        if (animals && gear.getType() == Material.ARMADILLO_SCUTE) {
            previewArmor(player, gear);
            return;
        }
        if (!anvils && !grindstones && !smithing) return;
        ItemStack material = player.getInventory().getItemInOffHand();
        boolean filled = !material.isEmpty();
        var worn = smithing && !filled ? ItemComponents.wornSlot(gear) : null;
        if (!filled && worn == null) return;
        boolean repair = filled && anvils && gear.isRepairableBy(material);
        boolean pair = filled && (anvils || grindstones) && matchingPair(gear, material);
        var first = pair ? ItemComponents.wear(gear) : null;
        var single = grindstones && first == null && material.getType() == Material.BOOK ? GrindstoneReading.single(gear) : null;
        boolean canGrind = grindstones && (first != null || single != null);
        boolean canAnvil = repair ? ItemComponents.materialRepair(gear)
                : anvils && first != null && ItemComponents.anvilPair(gear, material);
        boolean compare = worn != null || filled && smithing
                && ItemComponents.comparisonGear(gear) && ItemComponents.comparisonGear(material);
        if (!canAnvil && !canGrind && !compare) return;

        var hit = Sightline.block(player, player.getEyeLocation(), 6);
        if (hit == null) return;
        var block = hit.getHitBlock();
        Material type = block.getType();
        boolean supported = switch (type) {
            case SMITHING_TABLE -> compare;
            case GRINDSTONE -> canGrind;
            case ANVIL, CHIPPED_ANVIL, DAMAGED_ANVIL -> canAnvil;
            default -> false;
        };
        if (!supported) return;
        Location base = block.getLocation();
        if (!ActivityLabels.canInspect(player, base)) return;
        if (type == Material.SMITHING_TABLE) {
            var other = worn == null ? material : player.getInventory().getItem(worn);
            var text = GearComparison.hands(gear, other, worn != null);
            if (text != null) labels.showPrivateText(player, base.add(.5, 1.15, .5), text, 100);
            return;
        }
        Component estimate;
        if (type == Material.GRINDSTONE && single != null) {
            estimate = single.preview();
        } else if (type != Material.GRINDSTONE && repair) {
            estimate = materialEstimate(gear, material);
        } else {
            estimate = combine(first, ItemComponents.wear(material), type == Material.GRINDSTONE);
            if (estimate != null && type == Material.GRINDSTONE) {
                estimate = GrindstoneReading.withExperience(estimate, gear, material);
            } else if (estimate != null && ItemComponents.plainSacrifice(material)) {
                estimate = withCost(estimate, gear, material, 2);
            }
        }
        if (estimate != null) labels.showPrivateText(player, base.add(.5, 1.15, .5), estimate, 60);
    }

    static boolean matchingPair(ItemStack gear, ItemStack material) {
        return gear.getType() == material.getType() && gear.getAmount() == 1 && material.getAmount() == 1;
    }

    private void previewArmor(Player player, ItemStack scutes) {
        if (ItemComponents.hidesName(scutes)) return;
        var eye = player.getEyeLocation();
        Wolf wolf = Sightline.entity(player, eye, Wolf.class, 6);
        if (wolf == null || !wolf.isTamed() || !player.getUniqueId().equals(wolf.getOwnerUniqueId())) return;
        Location point = MobLabels.visiblePoint(player, wolf, eye);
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

    static Component combine(ItemComponents.Wear first, ItemComponents.Wear second, boolean grinding) {
        if (first == null || second == null) return null;
        int maximum = grinding ? Math.max(first.maximum(), second.maximum()) : first.maximum();
        int percent = grinding ? 5 : 12;
        // Vanilla computes the bonus with integer multiplication. Skip custom values that would overflow.
        if (maximum > Integer.MAX_VALUE / percent) return null;
        int bonus = maximum * percent / 100;
        long total = (long) first.remaining() + second.remaining() + bonus;
        if (total > Integer.MAX_VALUE || total <= first.remaining()) return null;
        int after = Math.min((int) total, maximum);
        String detail = first.remaining() + " + " + second.remaining() + " + " + bonus + " bonus";
        if (total > maximum) detail += " · " + (total - maximum) + " excess";
        String station = grinding ? "Grindstone" : "Anvil";
        Component result = Component.text(station + " · " + after + "/" + maximum + " durability", NamedTextColor.AQUA)
                .appendNewline().append(Component.text(detail, NamedTextColor.GOLD));
        return grinding ? result.appendNewline().append(Component.text("Removes non-curse enchantments", NamedTextColor.RED))
                : result;
    }

    static Component materialEstimate(ItemStack gear, ItemStack material) {
        if (ItemComponents.hidesName(material)) return null;
        var repair = repair(gear, material.getAmount(), false);
        return repair == null ? null : withCost(repair.text(), gear, material, repair.used());
    }

    // Unchanged names and no enchantment transfers. Open menus use their actual server limit instead.
    static Component withCost(Component text, ItemStack gear, ItemStack material, int work) {
        Integer left = ItemComponents.priorWork(gear), right = ItemComponents.priorWork(material);
        if (left == null || right == null) return text;
        int cost = (int) Math.min(Integer.MAX_VALUE, (long) left + right + work);
        boolean expensive = cost >= 40;
        return text.appendNewline().append(Component.text("Survival · " + levels(cost) + (expensive ? " · Too expensive" : ""),
                expensive ? NamedTextColor.RED : NamedTextColor.GREEN));
    }

    static String levels(int cost) {
        return cost + (cost == 1 ? " level" : " levels");
    }

    static Component estimate(ItemStack gear, int available, boolean worn) {
        var repair = repair(gear, available, worn);
        return repair == null ? null : repair.text();
    }

    private record Repair(Component text, int used) {}

    private static Repair repair(ItemStack gear, int available, boolean worn) {
        var wear = ItemComponents.wear(gear);
        if (wear == null) return null;
        int maximum = wear.maximum();
        // Wolves repair worn armor by an eighth (float in vanilla), anvils by a quarter.
        int perPiece = worn ? (int) (maximum * .125f) : maximum / 4;
        if (perPiece <= 0 || available <= 0) return null;
        int needed = Math.ceilDiv(wear.damage(), perPiece);
        int before = wear.remaining();
        int after = available >= needed ? maximum : before + perPiece * available;
        Component text = Component.text("Durability · " + before + " → " + after + "/" + maximum, NamedTextColor.AQUA)
                .append(Component.newline()).append(Component.text(needed + " needed · " + available + " held",
                        available >= needed ? NamedTextColor.GREEN : NamedTextColor.GOLD));
        return new Repair(text, Math.min(needed, available));
    }
}
