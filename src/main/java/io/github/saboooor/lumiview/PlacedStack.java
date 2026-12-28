package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/** A group of items of one kind, with book piles ordered bottom first. */
final class PlacedStack {
    static final int MAX_ITEMS = 4;
    private static final int LEGACY_MAX_BOOKS = 8;
    // Groups of four are stored row by row. Walk the outside clockwise from above.
    private static final int[] CLOCKWISE = {1, 3, 0, 2};
    private static final int[] COUNTERCLOCKWISE = {2, 0, 3, 1};

    private enum Kind { BOOKS, FOODS, DISCS, DYES, ARROWS, ARTIFACTS, BOTTLES, TREASURES, SAMPLES, PLANTS, LANTERNS, TOOL }

    private final List<ItemStack> items;
    private final float rotation;
    private final Kind kind;

    PlacedStack(List<ItemStack> items) { this(items, 90); }

    PlacedStack(List<ItemStack> items, float rotation) {
        if (!Float.isFinite(rotation)) throw new IllegalArgumentException("Invalid placed stack rotation");
        if (items.isEmpty() || items.size() > LEGACY_MAX_BOOKS) throw new IllegalArgumentException("Invalid placed stack size");
        this.rotation = rotation;
        // Classify once per edit. Validation and hover checks run repeatedly on the same snapshot.
        var first = items.getFirst();
        if (allBooks(items)) kind = Kind.BOOKS;
        else if (FlatItemModel.isFood(first)) kind = Kind.FOODS;
        else if (FlatItemModel.isDisc(first)) kind = Kind.DISCS;
        else if (FlatItemModel.isDye(first)) kind = Kind.DYES;
        else if (FlatItemModel.isArrow(first)) kind = Kind.ARROWS;
        else if (FlatItemModel.isArtifact(first)) kind = Kind.ARTIFACTS;
        else if (PlacedItems.isBottle(first)) kind = Kind.BOTTLES;
        else if (ToolModel.isTool(first)) kind = Kind.TOOL;
        else if (SampleModel.isSample(first)) kind = Kind.SAMPLES;
        else if (PlantModel.isPlant(first)) kind = Kind.PLANTS;
        else if (LanternModel.isLantern(first)) kind = Kind.LANTERNS;
        else if (TreasureModel.isTreasure(first)) kind = Kind.TREASURES;
        else throw new IllegalArgumentException("Invalid placed item");
        if (!books() && items.size() > (tool() ? 1 : MAX_ITEMS)) throw new IllegalArgumentException("Too many placed items");
        List<ItemStack> copies = new ArrayList<>(items.size());
        for (ItemStack item : items) {
            if (!copies.isEmpty() && !books() && !matches(item)) throw new IllegalArgumentException("Mixed placed item group");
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
    boolean potions() {
        return kind == Kind.BOTTLES && items.stream().anyMatch(item -> PotionReading.form(item.getType()) != null);
    }
    boolean discs() { return kind == Kind.DISCS; }
    boolean dyes() { return kind == Kind.DYES; }
    boolean arrows() { return kind == Kind.ARROWS; }
    boolean artifacts() { return kind == Kind.ARTIFACTS; }
    boolean treasures() { return kind == Kind.TREASURES; }
    boolean samples() { return kind == Kind.SAMPLES; }
    boolean lanterns() { return kind == Kind.LANTERNS; }
    boolean showsSupplies() { return samples() || treasures() || kind == Kind.PLANTS || lanterns() || dyes() || arrows() || artifacts(); }
    boolean usesItemDisplay() { return foods() || discs() || dyes() || arrows() || artifacts() || tool(); }
    boolean tool() { return kind == Kind.TOOL; }
    boolean sameKind(PlacedStack other) { return kind == other.kind; }
    boolean rotatable() { return kind != Kind.BOTTLES; }

    boolean canEdit(Material tool) {
        return switch (tool) {
            case STICK -> rotatable();
            case FEATHER -> books() && items.size() > 1;
            case BRUSH -> !books() && items.size() > 1;
            default -> false;
        };
    }

    float targetHeight(int index) {
        return treasures() ? TreasureModel.targetHeight(items.get(index).getType()) : height();
    }

    List<PotionModel.Part> blockParts(int index, boolean compact) {
        var item = items.get(index);
        return switch (kind) {
            case BOOKS -> BookModel.parts(item.getType(), compact);
            case BOTTLES -> PotionModel.parts(item.getType(), PotionModel.liquid(item), compact);
            case TREASURES -> TreasureModel.parts(item.getType());
            case SAMPLES -> SampleModel.parts(item.getType());
            case PLANTS -> PlantModel.parts(item.getType());
            case LANTERNS -> LanternModel.parts(item.getType());
            case FOODS, DISCS, DYES, ARROWS, ARTIFACTS, TOOL -> throw new IllegalStateException("This group uses item displays");
        };
    }

    float height() {
        return switch (kind) {
            case BOOKS -> items.size() * BookModel.THICKNESS;
            case FOODS, DISCS, DYES, ARROWS, ARTIFACTS -> FlatItemModel.HEIGHT;
            case BOTTLES -> PotionModel.HEIGHT;
            case TREASURES -> TreasureModel.HEIGHT;
            case SAMPLES -> SampleModel.SIZE;
            case PLANTS -> PlantModel.SIZE;
            case LANTERNS -> LanternModel.HEIGHT;
            case TOOL -> ToolModel.HEIGHT;
        };
    }

    float width() {
        return switch (kind) {
            case BOOKS -> BookModel.WIDTH;
            case FOODS, DISCS, DYES, ARROWS, ARTIFACTS -> FlatItemModel.WIDTH;
            case BOTTLES -> PotionModel.WIDTH;
            case TREASURES -> TreasureModel.WIDTH;
            case SAMPLES -> SampleModel.WIDTH;
            case PLANTS -> PlantModel.SIZE;
            case LANTERNS -> LanternModel.WIDTH;
            case TOOL -> ToolModel.WIDTH;
        };
    }

    PotionModel.Offset offset(int index) {
        return switch (kind) {
            case BOOKS, TOOL -> new PotionModel.Offset(0, 0);
            case TREASURES, SAMPLES, PLANTS, LANTERNS -> TreasureModel.offset(items.size(), index);
            // Flat items need a gap between their wider pickup targets.
            case FOODS, DISCS, DYES, ARROWS, ARTIFACTS -> PotionModel.Offset.grid(items.size(), index, .24f);
            case BOTTLES -> PotionModel.offset(items.size(), index);
        };
    }

    boolean canAdd(ItemStack item) {
        return !tool() && items.size() < MAX_ITEMS && accepts(item);
    }

    private boolean accepts(ItemStack item) {
        // Legacy food groups can contain edible books, but new books always go into piles.
        return (!foods() || !BookModel.isBook(item)) && matches(item);
    }

    private boolean matches(ItemStack item) {
        return switch (kind) {
            case BOOKS -> BookModel.isBook(item);
            case FOODS -> FlatItemModel.isFood(item);
            case DISCS -> FlatItemModel.isDisc(item);
            case DYES -> FlatItemModel.isDye(item);
            case ARROWS -> FlatItemModel.isArrow(item);
            case ARTIFACTS -> FlatItemModel.isArtifact(item);
            case BOTTLES -> PlacedItems.isBottle(item);
            case TREASURES -> TreasureModel.isTreasure(item);
            case SAMPLES -> SampleModel.isSample(item);
            case PLANTS -> PlantModel.isPlant(item);
            case LANTERNS -> LanternModel.isLantern(item);
            case TOOL -> ToolModel.isTool(item);
        };
    }

    PlacedStack add(ItemStack item) {
        if (!canAdd(item)) throw new IllegalArgumentException("Cannot add to this placed stack");
        List<ItemStack> updated = new ArrayList<>(items);
        updated.add(item);
        return new PlacedStack(updated, rotation);
    }

    PlacedStack replace(int index, ItemStack item) {
        if (!accepts(item) || items.get(index).isSimilar(item)) return this;
        List<ItemStack> updated = new ArrayList<>(items);
        updated.set(index, item);
        return new PlacedStack(updated, rotation);
    }

    // Older releases allowed eight books. Keep those records readable until their chunks load.
    List<ItemStack> overflow() {
        return items.size() <= MAX_ITEMS ? List.of() : items.subList(MAX_ITEMS, items.size());
    }

    PlacedStack limited() {
        return items.size() <= MAX_ITEMS ? this : new PlacedStack(items.subList(0, MAX_ITEMS), rotation);
    }

    PlacedStack without(int index) {
        List<ItemStack> updated = new ArrayList<>(items);
        updated.remove(index);
        return updated.isEmpty() ? null : new PlacedStack(updated, rotation);
    }

    PlacedStack withoutTop() { return without(items.size() - 1); }

    PlacedStack cycleBooks(boolean reverse) {
        List<ItemStack> updated = new ArrayList<>(items);
        Collections.rotate(updated, reverse ? -1 : 1);
        return new PlacedStack(updated, rotation);
    }

    PlacedStack brush(int index, boolean reverse) {
        if (books() || items.size() < 2) return this;
        int next = items.size() == 4 ? (reverse ? COUNTERCLOCKWISE : CLOCKWISE)[index]
                : Math.floorMod(index + (reverse ? -1 : 1), items.size());
        return swap(index, next);
    }

    PlacedStack swap(int index, int next) {
        if (books() || index == next) return this;
        if (items.get(index).isSimilar(items.get(next))) return this;
        List<ItemStack> updated = new ArrayList<>(items);
        Collections.swap(updated, index, next);
        return new PlacedStack(updated, rotation);
    }

    PlacedStack quarterTurn(boolean reverse) {
        float turned = (rotation % 360 + (reverse ? -90 : 90)) % 360;
        return new PlacedStack(items, turned < 0 ? turned + 360 : turned);
    }
}
