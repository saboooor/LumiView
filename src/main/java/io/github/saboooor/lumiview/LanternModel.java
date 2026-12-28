package io.github.saboooor.lumiview;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/** Standing lanterns have a six-pixel base. Leave space for the handle and diagonal turns. */
final class LanternModel {
    static final float WIDTH = 7f / 16;
    static final float HEIGHT = .5f;
    private static final Map<Material, List<PotionModel.Part>> MODELS = new EnumMap<>(Material.class);

    static {
        for (Material type : List.of(Material.LANTERN, Material.SOUL_LANTERN,
                Material.COPPER_LANTERN, Material.EXPOSED_COPPER_LANTERN, Material.WEATHERED_COPPER_LANTERN,
                Material.OXIDIZED_COPPER_LANTERN, Material.WAXED_COPPER_LANTERN, Material.WAXED_EXPOSED_COPPER_LANTERN,
                Material.WAXED_WEATHERED_COPPER_LANTERN, Material.WAXED_OXIDIZED_COPPER_LANTERN)) {
            MODELS.put(type, List.of(PotionModel.Part.miniature(type, .75f)));
        }
    }

    private LanternModel() {}

    static boolean isLantern(ItemStack item) {
        return item != null && item.getAmount() > 0 && MODELS.containsKey(item.getType()) && !FlatItemModel.isFood(item);
    }

    static List<PotionModel.Part> parts(Material type) { return MODELS.get(type); }
}
