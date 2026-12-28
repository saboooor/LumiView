package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.Test;

class PlacedStackTest {
    private ItemStack item(Material type, ItemMeta metadata, int count) {
        ItemStack item = mock(ItemStack.class);
        AtomicInteger amount = new AtomicInteger(count);
        when(item.getType()).thenReturn(type);
        when(item.getAmount()).thenAnswer(call -> amount.get());
        doAnswer(call -> { amount.set(call.getArgument(0)); return null; }).when(item).setAmount(anyInt());
        when(item.getItemMeta()).thenReturn(metadata);
        when(item.clone()).thenAnswer(call -> item(type, metadata, amount.get()));
        return item;
    }

    @Test
    void eachPickupTargetStaysOnTheTableAndClearOfEveryOtherTarget() {
        for (Material type : List.of(Material.APPLE, Material.GLASS_BOTTLE, Material.DIAMOND, Material.RED_WOOL, Material.POPPY,
                Material.MUSIC_DISC_13, Material.LANTERN, Material.PRIZE_POTTERY_SHERD, Material.CYAN_DYE, Material.TIPPED_ARROW)) {
            for (int size = 1; size <= PlacedStack.MAX_ITEMS; size++) {
                var group = new PlacedStack(java.util.Collections.nCopies(size, item(type, null, 1)));
                for (int i = 0; i < size; i++) {
                    var point = group.offset(i);
                    assertTrue(Math.abs(point.x()) + group.width() / 2 <= .5);
                    assertTrue(Math.abs(point.z()) + group.width() / 2 <= .5);
                    for (int j = 0; j < i; j++) {
                        var other = group.offset(j);
                        assertTrue(Math.abs(point.x() - other.x()) > group.width()
                                || Math.abs(point.z() - other.z()) > group.width(),
                                type + " group of " + size + " overlaps at " + i + " and " + j);
                    }
                }
            }
        }
    }

    @Test
    void lanternsKeepTheirFinishAndNameAndMixOnlyWithOtherLanterns() {
        var name = mock(ItemMeta.class);
        var named = item(Material.WAXED_OXIDIZED_COPPER_LANTERN, name, 12);
        var row = new PlacedStack(List.of(named), 180);
        assertTrue(row.lanterns());
        assertTrue(row.showsSupplies());
        assertTrue(row.rotatable());
        assertEquals(12, named.getAmount());
        assertEquals(1, row.top().getAmount());
        assertEquals(name, row.top().getItemMeta());
        assertFalse(row.canAdd(item(Material.SEA_LANTERN, null, 1)));
        assertFalse(row.canAdd(item(Material.OAK_PLANKS, null, 1)));
        var full = row.add(item(Material.LANTERN, null, 1)).add(item(Material.SOUL_LANTERN, null, 1))
                .add(item(Material.COPPER_LANTERN, null, 1));
        assertFalse(full.canAdd(named));
        var moved = full.brush(0, false).quarterTurn(false);
        assertEquals(270, moved.rotation());
        assertEquals(name, moved.items().get(1).getItemMeta());
        assertEquals(Material.WAXED_OXIDIZED_COPPER_LANTERN, moved.blockParts(1, false).getFirst().material());
        assertEquals(moved.blockParts(1, false), moved.blockParts(1, true));
        assertEquals(3, moved.without(0).items().size());
        assertThrows(IllegalArgumentException.class, () -> new PlacedStack(List.of(named, item(Material.TORCH, null, 1))));
    }

    @Test
    void discCollectionPreservesOrderNamesAndRotationWithoutMixingInFoodOrFragments() {
        var meta = mock(ItemMeta.class);
        var first = item(Material.MUSIC_DISC_CAT, meta, 6);
        var next = item(Material.MUSIC_DISC_MELLOHI, null, 1);
        var snack = item(Material.COOKIE, null, 1);
        var one = new PlacedStack(List.of(first), 0);
        assertTrue(one.discs());
        assertFalse(one.foods());
        assertEquals(6, first.getAmount());
        assertEquals(1, one.top().getAmount());
        assertFalse(one.canAdd(item(Material.DISC_FRAGMENT_5, null, 1)));
        assertFalse(one.canAdd(snack));
        assertFalse(new PlacedStack(List.of(snack)).canAdd(first));
        assertThrows(IllegalArgumentException.class, () -> new PlacedStack(List.of(first, snack)));
        var four = one.add(next).add(next).add(next).brush(0, false).quarterTurn(false);
        assertFalse(four.canAdd(next));
        assertEquals(90, four.rotation());
        assertSame(meta, four.items().get(1).getItemMeta());
        assertEquals(3, four.without(1).items().size());
        assertTrue(four.without(1).items().stream().allMatch(it -> it.getType() == Material.MUSIC_DISC_MELLOHI));
    }

    @Test
    void arrowDisplaysKeepIndividualEffectsAndRejectRocketsAndOtherFlatItems() {
        var effects = mock(ItemMeta.class);
        var tipped = item(Material.TIPPED_ARROW, effects, 17);
        var plain = item(Material.ARROW, null, 3);
        var spectral = item(Material.SPECTRAL_ARROW, null, 1);
        var one = new PlacedStack(List.of(tipped));
        assertTrue(one.usesItemDisplay());
        assertTrue(one.showsSupplies());
        assertFalse(one.canAdd(item(Material.FIREWORK_ROCKET, null, 1)));
        assertFalse(one.canAdd(item(Material.RED_DYE, null, 1)));
        assertFalse(one.canAdd(item(Material.TIPPED_ARROW, null, 0)));
        assertThrows(IllegalArgumentException.class, () -> new PlacedStack(List.of(tipped, item(Material.STICK, null, 1))));
        var four = one.add(plain).add(spectral).add(plain).brush(0, false);
        assertEquals(17, tipped.getAmount());
        assertEquals(3, plain.getAmount());
        assertFalse(four.canAdd(tipped));
        assertSame(effects, four.items().get(1).getItemMeta());
        assertEquals(1, four.items().get(1).getAmount());
        assertEquals(List.of(Material.ARROW, Material.SPECTRAL_ARROW, Material.ARROW),
                four.without(1).items().stream().map(ItemStack::getType).toList());
    }

    @Test
    void dyePalettesKeepRepeatColorsAndSeparateThemFromOtherFlatItems() {
        var name = mock(ItemMeta.class);
        var blue = item(Material.BLUE_DYE, name, 16);
        var white = item(Material.WHITE_DYE, null, 2);
        var red = item(Material.RED_DYE, null, 1);
        var palette = new PlacedStack(List.of(blue), 90).add(white).add(white);
        assertTrue(palette.showsSupplies());
        assertTrue(palette.usesItemDisplay());
        assertFalse(palette.foods());
        assertFalse(palette.artifacts());
        assertEquals(16, blue.getAmount());
        assertEquals(2, white.getAmount());
        assertTrue(palette.items().stream().allMatch(it -> it.getAmount() == 1));
        for (var type : List.of(Material.MUSIC_DISC_5, Material.COOKIE, Material.HEART_POTTERY_SHERD, Material.LAPIS_LAZULI)) {
            var other = item(type, null, 1);
            assertFalse(palette.canAdd(other));
            assertSame(palette, palette.replace(0, other));
            assertThrows(IllegalArgumentException.class, () -> new PlacedStack(List.of(blue, other)));
        }
        var full = palette.add(red).quarterTurn(false).brush(0, true);
        assertEquals(180, full.rotation());
        assertFalse(full.canAdd(red));
        assertSame(name, full.items().get(2).getItemMeta());
        assertEquals(List.of(Material.WHITE_DYE, Material.WHITE_DYE, Material.RED_DYE),
                full.without(2).items().stream().map(ItemStack::getType).toList());
    }

    @Test
    void collectionsMixArtifactsPreserveNamesAndStaySeparateFromOtherFlatItems() {
        var meta = mock(ItemMeta.class);
        var sherd = item(Material.PRIZE_POTTERY_SHERD, meta, 4);
        var banner = item(Material.GLOBE_BANNER_PATTERN, null, 1);
        var trim = item(Material.DUNE_ARMOR_TRIM_SMITHING_TEMPLATE, null, 1);
        var upgrade = item(Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE, null, 1);
        var collection = new PlacedStack(List.of(sherd), 0).add(banner).add(trim);
        assertTrue(collection.usesItemDisplay());
        assertTrue(collection.showsSupplies());
        assertFalse(collection.discs());
        assertFalse(collection.foods());
        assertEquals(4, sherd.getAmount());
        assertEquals(1, collection.items().getFirst().getAmount());
        for (Material type : List.of(Material.MUSIC_DISC_5, Material.COOKIE, Material.BRICK, Material.DECORATED_POT)) {
            var other = item(type, null, 1);
            assertFalse(collection.canAdd(other));
            assertSame(collection, collection.replace(0, other));
            assertThrows(IllegalArgumentException.class, () -> new PlacedStack(List.of(sherd, other)));
        }
        var group = collection.add(upgrade).quarterTurn(true).brush(0, false);
        assertEquals(270, group.rotation());
        assertFalse(group.canAdd(sherd));
        assertSame(meta, group.items().get(1).getItemMeta());
        assertEquals(List.of(Material.GLOBE_BANNER_PATTERN, Material.DUNE_ARMOR_TRIM_SMITHING_TEMPLATE,
                Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE), group.without(1).items().stream().map(ItemStack::getType).toList());
    }

    @Test
    void brushingFollowsThePerimeterAndKeepsNamedItemsDistinct() {
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < 4; i++) items.add(item(Material.DIAMOND, mock(ItemMeta.class), 1));
        for (var order : List.of(List.of(0, 1), List.of(0, 1, 2), List.of(0, 1, 3, 2))) {
            var group = new PlacedStack(items.subList(0, order.size()), 270);
            for (int index = 0; index < order.size(); index++) {
                int from = order.get(index), to = order.get((index + 1) % order.size());
                var moved = group.brush(from, false);
                var restored = moved.brush(to, true);
                assertEquals(270, moved.rotation());
                for (int slot = 0; slot < order.size(); slot++) {
                    int source = slot == from ? to : slot == to ? from : slot;
                    assertSame(items.get(source).getItemMeta(), moved.items().get(slot).getItemMeta());
                    assertSame(items.get(slot).getItemMeta(), group.items().get(slot).getItemMeta());
                    assertSame(items.get(slot).getItemMeta(), restored.items().get(slot).getItemMeta());
                }
            }
        }
    }

    @Test
    void preservesDistinctBookMetadataAndRetrievesTopFirstWithoutChangingHeldStack() {
        ItemMeta firstMeta = mock(ItemMeta.class), secondMeta = mock(ItemMeta.class);
        ItemStack first = item(Material.WRITTEN_BOOK, firstMeta, 8);
        ItemStack second = item(Material.ENCHANTED_BOOK, secondMeta, 1);
        PlacedStack one = new PlacedStack(List.of(first));
        PlacedStack two = one.add(second);
        assertEquals(8, first.getAmount());
        assertEquals(1, one.top().getAmount());
        assertSame(secondMeta, two.top().getItemMeta());
        assertSame(firstMeta, two.withoutTop().top().getItemMeta());
        assertNull(one.withoutTop());
        assertEquals(1, one.items().size());
        assertEquals(2, two.items().size());
        first.setAmount(0);
        assertEquals(1, one.top().getAmount());
    }

    @Test
    void turningPreservesLayerOrderMetadataAndFractionalFacing() {
        ItemMeta bottom = mock(ItemMeta.class), top = mock(ItemMeta.class);
        PlacedStack original = new PlacedStack(List.of(
                item(Material.BOOK, bottom, 1), item(Material.WRITTEN_BOOK, top, 1)), -95.5f);
        PlacedStack turned = original.quarterTurn(false);
        assertEquals(354.5f, turned.rotation());
        assertEquals(84.5f, turned.quarterTurn(false).rotation());
        assertEquals(264.5f, turned.quarterTurn(true).rotation());
        assertEquals(174.5f, original.quarterTurn(true).rotation());
        assertEquals(-95.5f, original.rotation());
        assertSame(top, turned.top().getItemMeta());
        assertSame(bottom, turned.withoutTop().top().getItemMeta());
        assertNotSame(original.top(), turned.top());
    }

    @Test
    void capsBookStacksAndTracksDoubleThicknessHeight() {
        ItemStack book = item(Material.BOOK, mock(ItemMeta.class), 64);
        PlacedStack stack = new PlacedStack(List.of(book));
        for (int count = 1; count < PlacedStack.MAX_ITEMS; count++) {
            assertTrue(stack.canAdd(book));
            stack = stack.add(book);
        }
        assertEquals(4, stack.items().size());
        assertFalse(stack.canAdd(book));
        PlacedStack full = stack;
        assertThrows(IllegalArgumentException.class, () -> full.add(book));
        assertEquals(.75f, stack.height());
        assertEquals(64, book.getAmount());
    }

    @Test
    void rejectsMixedBottlesBooksAndInvalidSavedStacks() {
        ItemStack book = item(Material.BOOK, mock(ItemMeta.class), 1);
        ItemStack bottle = item(Material.POTION, mock(ItemMeta.class), 1);
        assertThrows(IllegalArgumentException.class, () -> new PlacedStack(List.of()));
        assertThrows(IllegalArgumentException.class, () -> new PlacedStack(List.of(book, bottle)));
        assertThrows(IllegalArgumentException.class, () -> new PlacedStack(List.of(bottle, book)));
        assertThrows(IllegalArgumentException.class, () -> new PlacedStack(java.util.Collections.nCopies(5, bottle)));
        assertThrows(IllegalArgumentException.class, () -> new PlacedStack(java.util.Collections.nCopies(9, book)));
        PlacedStack singleBottle = new PlacedStack(List.of(bottle));
        assertFalse(singleBottle.canAdd(book));
        assertTrue(singleBottle.canAdd(bottle));
        assertEquals(PotionModel.HEIGHT, singleBottle.height());
    }

    @Test
    void mixedBottleGroupsPreserveEachItemAndRemoveTheSelectedBottle() {
        ItemMeta potionMeta = mock(ItemMeta.class), breathMeta = mock(ItemMeta.class), honeyMeta = mock(ItemMeta.class);
        ItemStack potion = item(Material.POTION, potionMeta, 1);
        ItemStack breath = item(Material.DRAGON_BREATH, breathMeta, 16);
        ItemStack honey = item(Material.HONEY_BOTTLE, honeyMeta, 16);
        PlacedStack group = new PlacedStack(List.of(potion)).add(breath).add(honey);
        assertEquals(3, group.items().size());
        assertEquals(16, breath.getAmount());
        assertEquals(16, honey.getAmount());
        assertSame(breathMeta, group.items().get(1).getItemMeta());
        PlacedStack remaining = group.without(1);
        assertEquals(2, remaining.items().size());
        assertSame(potionMeta, remaining.items().getFirst().getItemMeta());
        assertSame(honeyMeta, remaining.items().getLast().getItemMeta());
        assertEquals(3, group.items().size());
        assertEquals(PotionModel.HEIGHT, group.height());
        assertNull(new PlacedStack(List.of(potion)).without(0));
        PlacedStack full = group.add(breath);
        assertEquals(4, full.items().size());
        assertFalse(full.canAdd(potion));
        assertFalse(full.canAdd(item(Material.BOOK, mock(ItemMeta.class), 1)));
        assertThrows(IllegalArgumentException.class, () -> full.add(potion));
    }

    @Test
    void preservesEveryBookWhenReducingLegacyEightBookPilesToFour() {
        List<ItemStack> books = new ArrayList<>();
        for (int i = 0; i < 8; i++) books.add(item(Material.WRITTEN_BOOK, mock(ItemMeta.class), 1));
        PlacedStack legacy = new PlacedStack(books);
        assertEquals(4, legacy.limited().items().size());
        assertEquals(4, legacy.overflow().size());
        for (int i = 0; i < 4; i++) {
            assertSame(books.get(i).getItemMeta(), legacy.limited().items().get(i).getItemMeta());
            assertSame(books.get(i + 4).getItemMeta(), legacy.overflow().get(i).getItemMeta());
        }
        assertFalse(legacy.canAdd(books.getFirst()));
        assertTrue(legacy.limited().overflow().isEmpty());
    }

    @Test
    void keepsPlacementOrientationWhenStackingRetrievingAndMigrating() {
        ItemStack book = item(Material.BOOK, mock(ItemMeta.class), 1);
        PlacedStack pile = new PlacedStack(List.of(book), -90);
        assertEquals(-90, pile.add(book).rotation());
        assertEquals(-90, pile.add(book).withoutTop().rotation());
        PlacedStack legacy = new PlacedStack(java.util.Collections.nCopies(8, book), 180);
        assertEquals(180, legacy.limited().rotation());
    }

    @Test
    void capturesIndependentOrderedListForPersistence() {
        ItemStack written = item(Material.WRITTEN_BOOK, mock(ItemMeta.class), 1);
        ItemStack enchanted = item(Material.ENCHANTED_BOOK, mock(ItemMeta.class), 1);
        List<ItemStack> saved = new ArrayList<>(List.of(written, enchanted));
        PlacedStack restored = new PlacedStack(saved);
        saved.clear();
        assertEquals(Material.WRITTEN_BOOK, restored.items().getFirst().getType());
        assertEquals(Material.ENCHANTED_BOOK, restored.top().getType());
        assertThrows(UnsupportedOperationException.class, () -> restored.items().clear());
    }

    @Test
    void repeatedValidationAndHoverQueriesDoNotRereadSavedItemData() {
        for (Material type : List.of(Material.WRITTEN_BOOK, Material.APPLE, Material.POTION, Material.EMERALD)) {
            ItemStack original = item(type, mock(ItemMeta.class), 1);
            PlacedStack group = new PlacedStack(List.of(original, original, original, original));
            Object[] copies = group.items().toArray();
            clearInvocations(copies);
            assertEquals(type == Material.WRITTEN_BOOK, group.books());
            assertEquals(type == Material.APPLE, group.foods());
            assertTrue(group.height() > 0);
            assertTrue(group.width() > 0);
            verifyNoInteractions(copies);
        }
    }

    @Test
    void deskClocksKeepTheirNameAndOnlyOccupyOneDisplaySpace() {
        var name = mock(ItemMeta.class);
        var clock = item(Material.CLOCK, name, 8);
        var placed = new PlacedStack(List.of(clock), 90).quarterTurn(false);
        assertTrue(placed.tool());
        assertEquals(1, placed.top().getAmount());
        assertSame(name, placed.top().getItemMeta());
        assertEquals(8, clock.getAmount());
        assertEquals(180, placed.rotation());
        assertFalse(placed.canAdd(clock));
        assertNull(placed.withoutTop());
    }

    @Test
    void aSingleToolKeepsDamageAndEnchantmentsAndCannotJoinAGroup() {
        var meta = mock(ItemMeta.class);
        var tool = item(Material.NETHERITE_SWORD, meta, 1);
        var placed = new PlacedStack(List.of(tool)).quarterTurn(false);
        assertTrue(placed.tool());
        assertFalse(placed.canAdd(tool));
        assertSame(meta, placed.top().getItemMeta());
        assertNotSame(tool, placed.top());
        assertEquals(new PotionModel.Offset(0, 0), placed.offset(0));
        assertNull(placed.withoutTop());
        assertThrows(IllegalArgumentException.class, () -> new PlacedStack(List.of(tool, tool)));
        assertThrows(IllegalArgumentException.class, () -> new PlacedStack(List.of(tool, item(Material.EMERALD, meta, 1))));
        try (var food = mockStatic(FlatItemModel.class)) {
            food.when(() -> FlatItemModel.isFood(tool)).thenReturn(true);
            assertTrue(new PlacedStack(List.of(tool)).foods());
        }
    }

    @Test
    void treasuresKeepMetadataAndDoNotMixWithEdibleCustomDiamonds() {
        ItemMeta name = mock(ItemMeta.class);
        var gem = item(Material.DIAMOND, name, 32);
        var bar = item(Material.COPPER_INGOT, mock(ItemMeta.class), 1);
        var display = new PlacedStack(List.of(bar, gem, bar, gem));
        assertTrue(display.treasures());
        assertNotSame(gem, display.top());
        assertEquals(32, gem.getAmount());
        assertEquals(1, display.top().getAmount());
        assertSame(name, display.without(2).top().getItemMeta());
        assertFalse(display.canAdd(bar));
        assertThrows(IllegalArgumentException.class, () -> new PlacedStack(List.of(bar, gem, bar, gem, bar)));
        assertThrows(IllegalArgumentException.class, () -> new PlacedStack(List.of(gem, item(Material.CARROT, name, 1))));
        try (var food = mockStatic(FlatItemModel.class)) {
            food.when(() -> FlatItemModel.isFood(gem)).thenReturn(true);
            assertTrue(new PlacedStack(List.of(gem)).foods());
            assertFalse(new PlacedStack(List.of(bar)).canAdd(gem));
            assertThrows(IllegalArgumentException.class, () -> new PlacedStack(List.of(bar, gem)));
        }
    }

    @Test
    void tinyGardensReturnTheirPlantsWithNamesAndKeepFoodComponentsSeparate() {
        var name = mock(ItemMeta.class);
        var poppy = item(Material.POPPY, name, 32);
        var cactus = item(Material.CACTUS, null, 8);
        var display = new PlacedStack(List.of(poppy), 0).add(cactus).brush(0, false).quarterTurn(false);
        assertEquals(90, display.rotation());
        assertEquals(Material.POTTED_CACTUS, display.blockParts(0, false).getFirst().material());
        assertEquals(Material.POTTED_POPPY, display.blockParts(1, true).getFirst().material());
        assertEquals(32, poppy.getAmount());
        assertEquals(Material.POPPY, display.top().getType());
        assertSame(name, display.top().getItemMeta());
        assertEquals(Material.CACTUS, display.withoutTop().top().getType());
        assertEquals(1, display.top().getAmount());
        assertFalse(display.canAdd(item(Material.OAK_LOG, null, 1)));
        assertFalse(display.add(cactus).add(poppy).canAdd(poppy));
        assertThrows(IllegalArgumentException.class, () -> new PlacedStack(List.of(poppy, item(Material.BOOK, null, 1))));
        try (var food = mockStatic(FlatItemModel.class)) {
            food.when(() -> FlatItemModel.isFood(poppy)).thenReturn(true);
            assertTrue(new PlacedStack(List.of(poppy)).foods());
            assertFalse(display.canAdd(poppy));
        }
    }

    @Test
    void palettesKeepTheOriginalBlocksThroughSwapsAndRemoval() {
        var name = mock(ItemMeta.class);
        var plank = item(Material.BAMBOO_PLANKS, name, 48);
        var wool = item(Material.CYAN_WOOL, null, 1);
        var glass = item(Material.GLASS, null, 32);
        var ore = item(Material.DIAMOND_ORE, null, 1);
        var display = new PlacedStack(List.of(plank), 90).add(wool).add(glass).add(ore);
        assertTrue(display.samples());
        assertEquals(48, plank.getAmount());
        assertTrue(display.items().stream().allMatch(piece -> piece.getAmount() == 1));
        assertFalse(display.canAdd(glass));
        assertThrows(IllegalArgumentException.class, () -> display.add(ore));
        var moved = display.brush(0, false).quarterTurn(false).without(0);
        assertEquals(180, moved.rotation());
        assertEquals(List.of(Material.BAMBOO_PLANKS, Material.GLASS, Material.DIAMOND_ORE),
                moved.items().stream().map(ItemStack::getType).toList());
        assertSame(name, moved.items().getFirst().getItemMeta());
        assertFalse(moved.canAdd(item(Material.DIAMOND, null, 1)));
        assertThrows(IllegalArgumentException.class, () -> new PlacedStack(List.of(plank, item(Material.POTION, null, 1))));
        try (var food = mockStatic(FlatItemModel.class)) {
            food.when(() -> FlatItemModel.isFood(glass)).thenReturn(true);
            assertTrue(new PlacedStack(List.of(glass)).foods());
            assertFalse(moved.canAdd(glass));
        }
    }

    @Test
    void validatesEachItemOnceWithoutLettingAnUnknownFirstItemSlipThrough() {
        var apple = item(Material.APPLE, null, 1);
        var bread = item(Material.BREAD, null, 1);
        var unsupported = item(Material.STRING, null, 1);
        assertThrows(IllegalArgumentException.class, () -> new PlacedStack(List.of(unsupported)));
        var pickaxe = item(Material.IRON_PICKAXE, null, 1);
        assertThrows(IllegalArgumentException.class, () -> new PlacedStack(List.of(pickaxe, pickaxe)));
        try (var food = mockStatic(FlatItemModel.class)) {
            food.when(() -> FlatItemModel.isFood(apple)).thenReturn(true);
            food.when(() -> FlatItemModel.isFood(bread)).thenReturn(true);
            var meal = new PlacedStack(List.of(apple, bread));
            assertTrue(meal.foods());
            food.verify(() -> FlatItemModel.isFood(apple), times(1));
            food.verify(() -> FlatItemModel.isFood(bread), times(1));
        }
    }

    @Test
    void customEdibleBooksKeepBookGeometryAndCannotJoinNewFoodGroups() {
        ItemStack book = item(Material.WRITTEN_BOOK, mock(ItemMeta.class), 1);
        ItemStack apple = item(Material.APPLE, mock(ItemMeta.class), 1);
        try (var food = mockStatic(FlatItemModel.class)) {
            // Simulate a custom FOOD component without loading Paper's component registry.
            food.when(() -> FlatItemModel.isFood(any())).thenReturn(true);
            PlacedStack pile = new PlacedStack(List.of(book, book));
            assertTrue(pile.books());
            assertFalse(pile.foods());
            assertEquals(2 * BookModel.THICKNESS, pile.height());
            assertFalse(new PlacedStack(List.of(apple)).canAdd(book));
            var meal = new PlacedStack(List.of(apple, apple));
            assertSame(meal, meal.replace(1, book));

            // Older versions allowed these groups. Every item must remain retrievable.
            PlacedStack legacy = new PlacedStack(List.of(apple, book, apple, book));
            assertFalse(legacy.books());
            assertTrue(legacy.foods());
            PlacedStack remaining = legacy.without(0);
            assertTrue(remaining.foods());
            assertFalse(remaining.books());
            assertTrue(remaining.without(1).books());
        }
    }

    @Test
    void groupsMixedFoodsUpToFourAndRejectsMixingWithBottlesOrBooks() {
        ItemStack apple = item(Material.APPLE, mock(ItemMeta.class), 1);
        ItemStack steak = item(Material.COOKED_BEEF, mock(ItemMeta.class), 1);
        ItemStack bread = item(Material.BREAD, mock(ItemMeta.class), 1);
        ItemStack cookie = item(Material.COOKIE, mock(ItemMeta.class), 1);
        ItemStack bottle = item(Material.POTION, mock(ItemMeta.class), 1);
        ItemStack book = item(Material.BOOK, mock(ItemMeta.class), 1);

        PlacedStack foods = new PlacedStack(List.of(apple), 180);
        assertTrue(foods.foods());
        assertFalse(foods.books());
        assertEquals(FlatItemModel.HEIGHT, foods.height());
        assertEquals(FlatItemModel.WIDTH, foods.width());
        assertFalse(foods.canAdd(bottle));
        assertFalse(foods.canAdd(book));
        assertThrows(IllegalArgumentException.class, () -> new PlacedStack(List.of(apple, bottle)));
        assertThrows(IllegalArgumentException.class, () -> new PlacedStack(List.of(apple, book)));

        PlacedStack full = foods.add(steak).add(bread).add(cookie);
        assertEquals(4, full.items().size());
        assertEquals(180, full.rotation());
        assertFalse(full.canAdd(apple));
        assertThrows(IllegalArgumentException.class, () -> full.add(apple));
        assertThrows(IllegalArgumentException.class, () -> new PlacedStack(java.util.Collections.nCopies(5, apple)));
    }
}
