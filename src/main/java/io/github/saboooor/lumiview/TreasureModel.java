package io.github.saboooor.lumiview;

import io.github.saboooor.lumiview.PotionModel.Offset;
import io.github.saboooor.lumiview.PotionModel.Part;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/** Low bars, cut gems and upright crystals, each with its own pickup target. */
final class TreasureModel {
    static final float WIDTH = .4f;
    static final float HEIGHT = .26f;
    private static final float OFFSET = .225f;
    private static final Map<Material, List<Part>> MODELS = Map.of(
            Material.IRON_INGOT, bar(Material.IRON_BLOCK, Material.LIGHT_GRAY_CONCRETE),
            Material.COPPER_INGOT, bar(Material.COPPER_BLOCK, Material.TERRACOTTA),
            Material.GOLD_INGOT, bar(Material.GOLD_BLOCK, Material.YELLOW_TERRACOTTA),
            Material.NETHERITE_INGOT, bar(Material.NETHERITE_BLOCK, Material.POLISHED_BLACKSTONE),
            Material.DIAMOND, gem(Material.DIAMOND_BLOCK, Material.CYAN_CONCRETE, Material.PACKED_ICE),
            Material.EMERALD, gem(Material.EMERALD_BLOCK, Material.GREEN_CONCRETE, Material.LIME_CONCRETE),
            Material.LAPIS_LAZULI, gem(Material.LAPIS_BLOCK, Material.BLUE_CONCRETE, Material.LIGHT_BLUE_CONCRETE),
            Material.AMETHYST_SHARD, crystal(Material.AMETHYST_BLOCK, Material.PURPLE_CONCRETE),
            Material.QUARTZ, crystal(Material.QUARTZ_BLOCK, Material.CALCITE));

    private TreasureModel() {}

    static boolean isTreasure(ItemStack item) {
        // Preserve existing displays of custom items with a food component.
        return item != null && item.getAmount() > 0 && MODELS.containsKey(item.getType()) && !FoodModel.isFood(item);
    }

    static List<Part> parts(Material material) { return MODELS.get(material); }

    static float targetHeight(Material material) {
        Part top = parts(material).getLast();
        return top.y() + top.height();
    }

    static Offset offset(int count, int index) {
        if (count == 1) return new Offset(0, 0);
        if (count == 3 && index == 2) return new Offset(0, OFFSET);
        float x = index % 2 == 0 ? -OFFSET : OFFSET;
        return new Offset(x, count == 2 ? 0 : index < 2 ? -OFFSET : OFFSET);
    }

    private static Part tier(Material material, float y, float width, float height, float depth) {
        return new Part(material, -width / 2, y, -depth / 2, width, height, depth);
    }

    private static List<Part> bar(Material metal, Material stamp) {
        return List.of(tier(metal, 0, .34f, .07f, .18f),
                tier(metal, .07f, .30f, .04f, .15f),
                tier(stamp, .11f, .085f, .008f, .05f));
    }

    private static List<Part> gem(Material stone, Material base, Material glint) {
        return List.of(tier(base, 0, .15f, .055f, .1f),
                tier(stone, .055f, .24f, .05f, .16f),
                tier(stone, .105f, .29f, .045f, .21f),
                tier(stone, .15f, .2f, .035f, .14f),
                new Part(glint, -.085f, .185f, -.05f, .07f, .008f, .035f));
    }

    private static List<Part> crystal(Material stone, Material base) {
        return List.of(tier(base, 0, .2f, .055f, .16f),
                tier(stone, .055f, .15f, .105f, .12f),
                tier(stone, .16f, .105f, .055f, .085f),
                tier(stone, .215f, .055f, .045f, .045f));
    }
}
