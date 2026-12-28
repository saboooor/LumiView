package io.github.saboooor.lumiview;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.joml.Matrix4f;

/** A single tool resting flat on a workbench, retaining its real item model. */
final class ToolModel {
    static final float WIDTH = .8f;
    static final float HEIGHT = .125f;

    private ToolModel() {}

    static boolean isTool(ItemStack item) {
        if (item == null || item.getAmount() <= 0) return false;
        // Keep saved items readable across data pack changes to tool tags.
        return switch (item.getType()) {
            case WOODEN_PICKAXE, STONE_PICKAXE, COPPER_PICKAXE, IRON_PICKAXE, GOLDEN_PICKAXE, DIAMOND_PICKAXE, NETHERITE_PICKAXE,
                    WOODEN_AXE, STONE_AXE, COPPER_AXE, IRON_AXE, GOLDEN_AXE, DIAMOND_AXE, NETHERITE_AXE,
                    WOODEN_SHOVEL, STONE_SHOVEL, COPPER_SHOVEL, IRON_SHOVEL, GOLDEN_SHOVEL, DIAMOND_SHOVEL, NETHERITE_SHOVEL,
                    WOODEN_HOE, STONE_HOE, COPPER_HOE, IRON_HOE, GOLDEN_HOE, DIAMOND_HOE, NETHERITE_HOE,
                    WOODEN_SWORD, STONE_SWORD, COPPER_SWORD, IRON_SWORD, GOLDEN_SWORD, DIAMOND_SWORD, NETHERITE_SWORD,
                    WOODEN_SPEAR, STONE_SPEAR, COPPER_SPEAR, IRON_SPEAR, GOLDEN_SPEAR, DIAMOND_SPEAR, NETHERITE_SPEAR,
                    TRIDENT, MACE, BOW, CROSSBOW, SHEARS, FISHING_ROD, BRUSH, FLINT_AND_STEEL, CLOCK -> !FlatItemModel.isFood(item);
            default -> false;
        };
    }

    static Matrix4f transform(float facing) {
        return new Matrix4f().translation(0, .035f, 0)
                .rotateY((float) Math.toRadians(facing))
                .rotateX((float) (Math.PI / 2))
                .scale(.75f);
    }
}
