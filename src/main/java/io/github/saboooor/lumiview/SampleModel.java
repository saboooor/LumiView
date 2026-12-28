package io.github.saboooor.lumiview;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/** One scaled block display per sample. No real blocks or block entities are placed. */
final class SampleModel {
    static final float SIZE = 5f / 16;
    // A square pickup target covers the diagonal even when the palette is turned.
    static final float WIDTH = (float) (SIZE * Math.sqrt(2));
    private static final Map<Material, List<PotionModel.Part>> MODELS = new EnumMap<>(Material.class);

    static {
        for (Material type : Material.values()) {
            if (supported(type)) {
                MODELS.put(type, List.of(new PotionModel.Part(type, -SIZE / 2, 0, -SIZE / 2, SIZE, SIZE, SIZE)));
            }
        }
    }

    private SampleModel() {}

    private static boolean supported(Material type) {
        String name = type.name();
        if (name.startsWith("LEGACY_") || name.startsWith("INFESTED_")) return false;
        return switch (type) {
            case TERRACOTTA, GLASS, TINTED_GLASS, BRICKS, ANCIENT_DEBRIS,
                    CRIMSON_STEM, WARPED_STEM, STRIPPED_CRIMSON_STEM, STRIPPED_WARPED_STEM -> true;
            default -> name.endsWith("_WOOL") || name.endsWith("_CONCRETE") || name.endsWith("_CONCRETE_POWDER")
                    || name.endsWith("_TERRACOTTA") || name.endsWith("_STAINED_GLASS")
                    || name.endsWith("_PLANKS") || name.endsWith("_LOG") || name.endsWith("_BRICKS") || name.endsWith("_ORE");
        };
    }

    static boolean isSample(ItemStack item) {
        return item != null && item.getAmount() > 0 && MODELS.containsKey(item.getType()) && !FoodModel.isFood(item);
    }

    static List<PotionModel.Part> parts(Material type) { return MODELS.get(type); }
}
