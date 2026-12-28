package io.github.saboooor.lumiview;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/** Show a potted miniature while storing only the plant the player placed. */
final class PlantModel {
    static final float SIZE = 7f / 16;
    private static final Map<Material, List<PotionModel.Part>> MODELS = new EnumMap<>(Material.class);

    static {
        for (Material pot : Material.values()) {
            if (!pot.name().startsWith("POTTED_")) continue;
            Material plant = switch (pot) {
                case POTTED_AZALEA_BUSH -> Material.AZALEA;
                case POTTED_FLOWERING_AZALEA_BUSH -> Material.FLOWERING_AZALEA;
                default -> Material.getMaterial(pot.name().substring("POTTED_".length()));
            };
            if (plant != null) MODELS.put(plant, List.of(PotionModel.Part.miniature(pot, SIZE)));
        }
    }

    private PlantModel() {}

    static boolean isPlant(ItemStack item) {
        return item != null && item.getAmount() > 0 && MODELS.containsKey(item.getType()) && !FlatItemModel.isFood(item);
    }

    static List<PotionModel.Part> parts(Material type) { return MODELS.get(type); }
}
