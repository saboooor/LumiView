package io.github.saboooor.lumiview;

import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Hatchable;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.block.data.type.PitcherCrop;
import org.bukkit.block.data.type.TurtleEgg;

/** Private readings for crops, soil and eggs inspected with empty hands. */
final class FarmInspection {
    private static final Component GROWN = Component.text("Fully grown", NamedTextColor.GREEN);

    private FarmInspection() {}

    static Component text(Block block) {
        Material type = block.getType();
        return switch (type) {
            case FARMLAND -> moisture(block);
            case TURTLE_EGG, SNIFFER_EGG -> eggText(block);
            case TORCHFLOWER -> withSoil(block, GROWN);
            case ATTACHED_MELON_STEM, ATTACHED_PUMPKIN_STEM -> {
                if (!(block.getBlockData() instanceof Directional stem)) yield null;
                String fruit = type == Material.ATTACHED_MELON_STEM ? "Melon" : "Pumpkin";
                String direction = stem.getFacing().name().toLowerCase(Locale.ROOT);
                yield withSoil(block, Component.text(fruit + " to the " + direction, NamedTextColor.GREEN));
            }
            case WHEAT, CARROTS, POTATOES, BEETROOTS, MELON_STEM, PUMPKIN_STEM, NETHER_WART, COCOA,
                    TORCHFLOWER_CROP, PITCHER_CROP -> growth(block, type);
            default -> null;
        };
    }

    private static Component eggText(Block block) {
        if (!(block.getBlockData() instanceof Hatchable egg)) return null;
        String name = "Sniffer egg";
        if (egg instanceof TurtleEgg turtles) {
            int count = turtles.getEggs();
            name = count + (count == 1 ? " turtle egg" : " turtle eggs");
        }
        // The last crack stage is still an egg. Hatch timing varies with server settings.
        String stage = " · Hatch stage " + (egg.getHatch() + 1) + "/" + (egg.getMaximumHatch() + 1);
        return Component.text(name, NamedTextColor.AQUA).append(Component.text(stage, NamedTextColor.GOLD));
    }

    private static Component growth(Block block, Material type) {
        if (!(block.getBlockData() instanceof Ageable crop)) return null;
        int age = crop.getAge(), maximum = crop.getMaximumAge();
        // The final step replaces the crop with a torchflower block.
        if (type == Material.TORCHFLOWER_CROP) maximum++;
        Component growth = age == maximum ? GROWN : Component.text("Growth " + age + "/" + maximum, NamedTextColor.GOLD);
        if (type == Material.COCOA || type == Material.NETHER_WART) return growth;
        if (crop instanceof PitcherCrop pitcher && pitcher.getHalf() == Bisected.Half.TOP) {
            if (block.getY() <= block.getWorld().getMinHeight()) return growth;
            block = block.getRelative(BlockFace.DOWN);
            if (block.getType() != Material.PITCHER_CROP) return growth;
        }
        return withSoil(block, growth);
    }

    private static Component withSoil(Block plant, Component growth) {
        if (plant.getY() <= plant.getWorld().getMinHeight()) return growth;
        Component soil = moisture(plant.getRelative(BlockFace.DOWN));
        return soil == null ? growth : growth.append(Component.text(" · ", NamedTextColor.GRAY)).append(soil);
    }

    private static Component moisture(Block block) {
        if (!(block.getBlockData() instanceof Farmland soil)) return null;
        int level = soil.getMoisture();
        return Component.text("Moisture " + level + "/" + soil.getMaximumMoisture(),
                level == 0 ? NamedTextColor.RED : NamedTextColor.AQUA);
    }
}
