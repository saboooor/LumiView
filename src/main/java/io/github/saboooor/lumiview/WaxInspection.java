package io.github.saboooor.lumiview;

import io.papermc.paper.world.WeatheringCopperState;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.entity.CopperGolem;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Check a finish without using honeycomb, opening a sign editor or changing a golem. */
record WaxInspection(ActivityLabels labels) implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack held) {
        if (held.getType() != Material.HONEYCOMB) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.trace(player, eye, 6, CopperGolem.class);
        if (hit == null) return;
        if (hit.getHitEntity() instanceof CopperGolem golem) {
            var point = MobLabels.visiblePoint(player, golem, eye);
            if (point == null) return;
            boolean waxed = golem.getOxidizing() instanceof CopperGolem.Oxidizing.Waxed;
            labels.showInspection(player, point, copper(golem.getWeatheringState(), waxed));
            return;
        }
        Component text = reading(hit.getHitBlock());
        if (text != null) labels.showInspection(player, Sightline.label(eye, hit), text);
    }

    static Component reading(Block block) {
        Material type = block.getType();
        if (type.name().endsWith("_SIGN") && block.getState(false) instanceof Sign sign) {
            return finish(sign.isWaxed());
        }
        return copperBlock(type);
    }

    static boolean isCopper(Material type) {
        return type.name().startsWith("WAXED_") || Material.getMaterial("WAXED_" + type.name()) != null;
    }

    static Component copperBlock(Material type) {
        if (!isCopper(type)) return null;
        String name = type.name();
        boolean waxed = name.startsWith("WAXED_");
        if (waxed) name = name.substring("WAXED_".length());
        // Lightning rods and golem statues follow the same prefixes as the building blocks.
        var stage = name.startsWith("EXPOSED_") ? WeatheringCopperState.EXPOSED
                : name.startsWith("WEATHERED_") ? WeatheringCopperState.WEATHERED
                : name.startsWith("OXIDIZED_") ? WeatheringCopperState.OXIDIZED
                : WeatheringCopperState.UNAFFECTED;
        return copper(stage, waxed);
    }

    private static Component copper(WeatheringCopperState stage, boolean waxed) {
        String name = switch (stage) {
            case UNAFFECTED -> "Fresh";
            case EXPOSED -> "Exposed";
            case WEATHERED -> "Weathered";
            case OXIDIZED -> "Oxidized";
        };
        return Component.text(name + " · ", NamedTextColor.AQUA).append(finish(waxed));
    }

    private static Component finish(boolean waxed) {
        return waxed ? Component.text("Waxed", NamedTextColor.GOLD) : Component.text("Unwaxed", NamedTextColor.WHITE);
    }
}
