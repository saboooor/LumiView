package io.github.saboooor.lumiview;

import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.joml.Matrix4f;

/** Foods, music discs, dyes, arrows and artifacts share a flat layout but stay in their own groups. */
final class FlatItemModel {
    static final float WIDTH = .45f;
    static final float HEIGHT = .15f;
    private static final float SCALE = .45f;
    private static final float BASE_Y = .025f;

    private FlatItemModel() {}

    static boolean isDisc(Material type) {
        return type.name().startsWith("MUSIC_DISC_");
    }

    static boolean isDisc(ItemStack item) {
        return item != null && item.getAmount() > 0 && isDisc(item.getType()) && !isFood(item);
    }

    // Saved displays must remain readable even if a data pack changes the ammunition tag.
    static boolean isArrow(ItemStack item) {
        if (item == null || item.getAmount() <= 0) return false;
        var type = item.getType();
        return (type == Material.ARROW || type == Material.SPECTRAL_ARROW || type == Material.TIPPED_ARROW) && !isFood(item);
    }

    static boolean isDye(ItemStack item) {
        return item != null && item.getAmount() > 0 && ArmorDye.pigment(item.getType()) && !isFood(item);
    }

    static boolean isArtifact(ItemStack item) {
        if (item == null || item.getAmount() <= 0) return false;
        Material type = item.getType();
        return (TemplateCopies.supports(type) || type.name().endsWith("_POTTERY_SHERD")
                || type.name().endsWith("_BANNER_PATTERN")) && !isFood(item);
    }

    static boolean isFood(ItemStack item) {
        if (item == null || item.getAmount() <= 0 || PlacedItems.isBottle(item)) return false;
        Material type = item.getType();
        if (type != null && isFoodMaterial(type)) return true;
        return Bukkit.getServer() != null && item.hasData(DataComponentTypes.FOOD);
    }

    private static boolean isFoodMaterial(Material type) {
        return switch (type) {
            case APPLE, GOLDEN_APPLE, ENCHANTED_GOLDEN_APPLE, MELON_SLICE, SWEET_BERRIES, GLOW_BERRIES,
                    CHORUS_FRUIT, CARROT, GOLDEN_CARROT, POTATO, BAKED_POTATO, POISONOUS_POTATO,
                    BEETROOT, DRIED_KELP, BEEF, COOKED_BEEF, PORKCHOP, COOKED_PORKCHOP,
                    MUTTON, COOKED_MUTTON, CHICKEN, COOKED_CHICKEN, RABBIT, COOKED_RABBIT,
                    COD, COOKED_COD, SALMON, COOKED_SALMON, TROPICAL_FISH, PUFFERFISH,
                    ROTTEN_FLESH, SPIDER_EYE, BREAD, COOKIE, PUMPKIN_PIE,
                    MUSHROOM_STEW, BEETROOT_SOUP, RABBIT_STEW, SUSPICIOUS_STEW -> true;
            default -> false;
        };
    }

    static Matrix4f transform(float offsetX, float offsetZ, float facing, int layer) {
        float angle = (float) Math.toRadians(facing + switch (layer) {
            case 0 -> -12;
            case 1 -> 15;
            case 2 -> -8;
            default -> 10;
        });
        return new Matrix4f()
                .translation(offsetX, BASE_Y, offsetZ)
                .rotateY(angle)
                .rotateX((float) (Math.PI / 2))
                .scale(SCALE);
    }
}
