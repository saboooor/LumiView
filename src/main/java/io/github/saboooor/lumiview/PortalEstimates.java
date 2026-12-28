package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameRules;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Vanilla portal planning uses the aimed block, without looking up a destination world. */
record PortalEstimates(ActivityLabels labels) implements SneakInspections.Tool {
    private static final int DEFAULT_BORDER = 29_999_984;

    @Override
    public void inspect(Player player, ItemStack held) {
        if (held.getType() != Material.FLINT_AND_STEEL) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null) return;
        var base = hit.getHitBlock();
        var type = base.getType();
        if (!target(type)) return;
        World world = eye.getWorld();
        if (!Boolean.FALSE.equals(world.getGameRuleValue(GameRules.REDUCED_DEBUG_INFO))) return;
        var text = reading(world, base.getX(), base.getZ());
        if (text == null) return;
        var inventory = player.getInventory();
        if (inventory.getItemInOffHand().getType() == Material.GOLD_INGOT) {
            var fire = player.getPotionEffect(PotionEffectType.FIRE_RESISTANCE);
            int ticks = fire != null && fire.hasIcon() ? fire.getDuration() : 0;
            text = text.appendNewline().append(gear(inventory.getArmorContents(), ticks));
        }
        labels.showInspection(player, Sightline.label(eye, hit), text);
    }

    static boolean target(Material type) {
        return type == Material.NETHER_PORTAL || ItemComponents.portalFrame(type);
    }

    static Component gear(ItemStack[] armor, int fireTicks) {
        String state = "No matching armor";
        for (var item : armor) {
            if (item == null || item.isEmpty()) continue;
            if (ItemComponents.hidesName(item)) state = "Hidden armor";
            else if (ItemComponents.piglinArmor(item.getType())) {
                state = "Armor recognized";
                break;
            }
        }
        // Show only complete seconds of protection remaining at the time of inspection.
        String time = fireTicks == PotionEffect.INFINITE_DURATION ? "∞" : fireTicks <= 0 ? "none shown"
                : fireTicks < 20 ? "<1s" : ActivityLabels.duration(fireTicks / 20 * 20);
        return Component.text("Piglins · " + state, NamedTextColor.GOLD).appendNewline()
                .append(Component.text("Fire Resistance · " + time, NamedTextColor.WHITE));
    }

    static Component reading(World world, int x, int z) {
        var environment = world.getEnvironment();
        if (environment == World.Environment.NORMAL && world.getCoordinateScale() == 1) {
            return coordinates("Nether", Math.floorDiv(x, 8), Math.floorDiv(z, 8));
        }
        if (environment == World.Environment.NETHER && world.getCoordinateScale() == 8) {
            if (x < -DEFAULT_BORDER / 8 || x >= DEFAULT_BORDER / 8 || z < -DEFAULT_BORDER / 8 || z >= DEFAULT_BORDER / 8) {
                return Component.text("Estimate outside the default Overworld border", NamedTextColor.GOLD);
            }
            return coordinates("Overworld", x * 8, z * 8);
        }
        return null;
    }

    private static Component coordinates(String destination, int x, int z) {
        return Component.text(destination + " estimate", NamedTextColor.AQUA)
                .append(Component.newline()).append(Component.text("X " + x + " · Z " + z, NamedTextColor.GREEN));
    }
}
