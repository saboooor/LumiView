package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.inventory.ItemStack;

/** A group of bottles or foods, or an ordered pile of individually preserved books, bottom first. */
final class PlacedStack {
    static final int MAX_BOOKS = 4;
    static final int MAX_BOTTLES = 4;
    static final int MAX_FOODS = 4;
    private static final int LEGACY_MAX_BOOKS = 8;

    private enum Kind { BOOKS, FOODS, BOTTLES }

    private final List<ItemStack> items;
    private final float rotation;
    private final Kind kind;

    PlacedStack(List<ItemStack> items) { this(items, 90); }

    PlacedStack(List<ItemStack> items, float rotation) {
        if (!Float.isFinite(rotation)) throw new IllegalArgumentException("Invalid placed stack rotation");
        if (items.isEmpty() || items.size() > LEGACY_MAX_BOOKS) throw new IllegalArgumentException("Invalid placed stack size");
        this.rotation = rotation;
        // Classify once per edit. Validation and hover checks run repeatedly on the same snapshot.
        kind = allBooks(items) ? Kind.BOOKS : FoodModel.isFood(items.getFirst()) ? Kind.FOODS : Kind.BOTTLES;
        List<ItemStack> copies = new ArrayList<>();
        for (ItemStack item : items) {
            boolean valid = switch (kind) {
                case BOOKS -> true;
                case FOODS -> items.size() <= MAX_FOODS && FoodModel.isFood(item);
                case BOTTLES -> items.size() <= MAX_BOTTLES && PlacedItems.isBottle(item);
            };
            if (!valid) throw new IllegalArgumentException("A placed stack must contain books, bottles, or foods");
            ItemStack copy = item.clone();
            copy.setAmount(1);
            copies.add(copy);
        }
        this.items = List.copyOf(copies);
    }

    // A custom FOOD component used to allow books into a food group. Keep those saves
    // usable in any retrieval order, and prefer a pile whenever only books remain.
    private static boolean allBooks(List<ItemStack> items) {
        for (ItemStack item : items) if (!BookModel.isBook(item)) return false;
        return true;
    }

    List<ItemStack> items() { return items; }
    float rotation() { return rotation; }
    ItemStack top() { return items.getLast(); }
    boolean books() { return kind == Kind.BOOKS; }
    boolean foods() { return kind == Kind.FOODS; }
    float height() { return books() ? items.size() * BookModel.THICKNESS : foods() ? FoodModel.HEIGHT : PotionModel.HEIGHT; }
    float width() { return books() ? BookModel.WIDTH : foods() ? FoodModel.WIDTH : PotionModel.WIDTH; }
    boolean canAdd(ItemStack item) {
        return switch (kind) {
            case BOOKS -> items.size() < MAX_BOOKS && BookModel.isBook(item);
            case FOODS -> items.size() < MAX_FOODS && !BookModel.isBook(item) && FoodModel.isFood(item);
            case BOTTLES -> items.size() < MAX_BOTTLES && PlacedItems.isBottle(item);
        };
    }

    PlacedStack add(ItemStack item) {
        if (!canAdd(item)) throw new IllegalArgumentException("Cannot add to this placed stack");
        List<ItemStack> updated = new ArrayList<>(items);
        updated.add(item);
        return new PlacedStack(updated, rotation);
    }

    // Older releases allowed eight books. Keep those records readable until their chunks load.
    List<ItemStack> overflow() {
        return items.size() <= MAX_BOOKS ? List.of() : items.subList(MAX_BOOKS, items.size());
    }

    PlacedStack limited() {
        return items.size() <= MAX_BOOKS ? this : new PlacedStack(items.subList(0, MAX_BOOKS), rotation);
    }

    PlacedStack without(int index) {
        List<ItemStack> updated = new ArrayList<>(items);
        updated.remove(index);
        return updated.isEmpty() ? null : new PlacedStack(updated, rotation);
    }

    PlacedStack withoutTop() { return without(items.size() - 1); }

    PlacedStack nextBook() {
        List<ItemStack> updated = new ArrayList<>(items);
        updated.addFirst(updated.removeLast());
        return new PlacedStack(updated, rotation);
    }

    PlacedStack quarterTurn() {
        float turned = (rotation % 360 + 90) % 360;
        return new PlacedStack(items, turned < 0 ? turned + 360 : turned);
    }
}
