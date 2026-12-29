package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.Test;

class PackedLocatorTest extends ItemComponentFixture {
    private final Player viewer = mock(Player.class);
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final ItemStack[] storage = new ItemStack[36];
    private final PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();

    private static ItemStack item(Material type, int amount) {
        var stack = mock(ItemStack.class);
        when(stack.getType()).thenReturn(type);
        when(stack.getAmount()).thenReturn(amount);
        return stack;
    }

    private ItemStack box(Material type, String name, ItemStack... items) {
        var box = item(type, 1);
        components.when(() -> ItemComponents.packedContents(box)).thenReturn(List.of(items));
        components.when(() -> ItemComponents.customName(box)).thenReturn(Component.text(name)
                .clickEvent(ClickEvent.runCommand("/do-not-embed")).hoverEvent(Component.text("Private")));
        return box;
    }

    private void prepare(ItemStack other) {
        when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
        when(viewer.getInventory()).thenReturn(inventory);
        when(inventory.getStorageContents()).thenReturn(storage);
        when(inventory.getItemInOffHand()).thenReturn(other);
    }

    private static void assertPlain(Component text) {
        assertNull(text.clickEvent());
        assertNull(text.hoverEvent());
        text.children().forEach(PackedLocatorTest::assertPlain);
    }

    @Test
    void namesAndMaterialsSearchOneLevelAndShowOnlyTheViewersLargestMatches() {
        var loose = item(Material.OAK_LOG, 64);
        var secret = item(Material.OAK_LOG, 64);
        var named = item(Material.STONE, 4);
        components.when(() -> ItemComponents.hidesName(secret)).thenReturn(true);
        components.when(() -> ItemComponents.customName(named)).thenReturn(Component.text("Oak Log Substitute"));
        var nested = box(Material.RED_BUNDLE, "Nested", loose);
        var locked = item(Material.SHULKER_BOX, 1);
        components.when(() -> ItemComponents.packedContents(locked)).thenReturn(null);
        storage[0] = loose;
        storage[1] = box(Material.BUNDLE, "Hot\nBar", named, secret, nested);
        storage[8] = locked;
        storage[9] = box(Material.BLUE_SHULKER_BOX, "Blue", item(Material.OAK_LOG, 20), named);
        storage[22] = box(Material.GREEN_BUNDLE, "Green", item(Material.OAK_LOG, 13));
        storage[35] = box(Material.RED_SHULKER_BOX, "Red", item(Material.OAK_LOG, 41));
        prepare(box(Material.YELLOW_BUNDLE, "Gold", item(Material.OAK_LOG, 13)));
        var result = PackedLocator.locate(viewer, "lv", "OAK_log", null);
        assertEquals("Packed matches × 95\nRow 3 · Slot 9 · Red × 41\nRow 1 · Slot 1 · Blue × 24"
                + "\nRow 2 · Slot 5 · Green × 13\nOffhand · Gold × 13\nHotbar 2 · Hot Bar × 4", plain.serialize(result));
        assertPlain(result);
        components.verify(() -> ItemComponents.packedContents(nested), never());
        components.verify(() -> ItemComponents.customName(locked), never());
        verify(inventory, never()).getArmorContents();
        verify(inventory, never()).getItemInMainHand();
        verify(viewer, never()).getEnderChest();
    }

    @Test
    void usesExactHeldSamplesAndRechecksVisibilityAndContentsOnTheNextCommand() {
        var sample = item(Material.STONE, 1);
        var same = item(Material.STONE, 4);
        var different = item(Material.STONE, 8);
        when(sample.isSimilar(same)).thenReturn(true);
        var copy = box(Material.BUNDLE, "Pack", same, different);
        prepare(copy);
        storage[0] = sample;
        storage[1] = copy;
        when(inventory.getItemInMainHand()).thenReturn(sample);
        assertEquals("Packed matches × 8\nHotbar 2 · Pack × 4\nOffhand · Pack × 4",
                plain.serialize(PackedLocator.locate(viewer, "lv", null, null)));
        components.verify(() -> ItemComponents.packedContents(copy));
        components.when(() -> ItemComponents.packedContents(copy)).thenReturn(null);
        assertEquals("No matches in carried boxes or bundles.", plain.serialize(PackedLocator.locate(viewer, "lv", null, null)));
        components.when(() -> ItemComponents.hidesName(sample)).thenReturn(true);
        assertTrue(plain.serialize(PackedLocator.locate(viewer, "lv", null, null)).contains("/lv locate packed"));
        verify(inventory, times(2)).getStorageContents();
        verify(sample, never()).setAmount(anyInt());
    }

    @Test
    void individualGoalsSkipTheListAndLooseOffhandButCountTheContentsOfAnOffhandBox() {
        var book = item(Material.WRITABLE_BOOK, 1);
        var box = box(Material.SHULKER_BOX, "Books", book);
        storage[3] = book;
        storage[7] = box;
        storage[19] = book;
        prepare(book);
        when(inventory.getHeldItemSlot()).thenReturn(3);
        var query = ShelfSearch.list(null, "?3x =writable_book");
        var result = PackedLocator.listEntry(inventory, query);
        assertTrue(plain.serialize(result).contains("Loose 1 · Packed 1 · Need 1"));
        assertPlain(result);
        assertTrue(plain.serialize(PackedLocator.results(inventory, query, 3)).contains("Loose 3 · Packed 1 · Ready"));
        var bag = box(Material.BUNDLE, "Travel", book);
        when(inventory.getItemInOffHand()).thenReturn(bag);
        var ready = plain.serialize(PackedLocator.listEntry(inventory, query));
        assertTrue(ready.contains("Loose 1 · Packed 2 · Ready"), ready);
        assertTrue(ready.contains("Offhand · Travel × 1"), ready);
        assertSame(book, storage[3]);
    }

    @Test
    void countsOverlappingShoppingTermsOnceAndIncludesCustomStacksAndUnlistedSlotsInTheTotal() {
        var logs = item(Material.OAK_LOG, 4);
        var single = box(Material.SHULKER_BOX, "Oak", logs);
        prepare(null);
        for (int i = 0; i < 5; i++) storage[i] = single;
        storage[34] = box(Material.SHULKER_BOX, "Pair", logs);
        when(storage[34].getAmount()).thenReturn(2);
        var list = ShelfSearch.list(null, "?oak\n?64x log");
        var text = plain.serialize(PackedLocator.results(inventory, list, 0));
        assertTrue(text.startsWith("Packed matches × 28\nRow 3 · Slot 8 · Pair × 8\nHotbar 1 · Oak × 4"));
        assertTrue(text.endsWith("Hotbar 4 · Oak × 4\n+ 1 more slot"));
        components.verify(() -> ItemComponents.packedContents(single));
        verify(inventory).getStorageContents();
    }

    private static ItemStack limited(Material type, int count, int limit) {
        var stack = item(type, count);
        when(stack.getMaxStackSize()).thenReturn(limit);
        return stack;
    }

    @Test
    void roomPrefersTheClosestWholeFitThenLargestPartialAndCountsAllSlots() {
        var sample = limited(Material.STONE, 32, 64);
        var pearls = limited(Material.ENDER_PEARL, 8, 16);
        var exact = box(Material.BUNDLE, "Half\nempty", pearls);
        storage[0] = sample;
        storage[1] = box(Material.SHULKER_BOX, "Spare");
        storage[2] = exact;
        storage[3] = exact;
        storage[5] = box(Material.RED_BUNDLE, "Small", limited(Material.SNOWBALL, 15, 16));
        storage[12] = box(Material.BUNDLE, "Medium", limited(Material.STONE, 40, 64));
        prepare(box(Material.BUNDLE, "Empty"));
        when(inventory.getItemInMainHand()).thenReturn(sample);
        var result = PackedLocator.room(viewer);
        assertEquals("Room for 1884 · Holding 32\nHotbar 3 · Half empty · Room 32\nHotbar 4 · Half empty · Room 32"
                + "\nOffhand · Empty · Room 64\nHotbar 2 · Spare · Room 1728\nRow 1 · Slot 4 · Medium · Room 24"
                + "\n+ 1 more slot", plain.serialize(result));
        assertPlain(result);
        components.verify(() -> ItemComponents.packedContents(exact));
        verify(sample, never()).setAmount(anyInt());
        verify(inventory, never()).getArmorContents();
        verify(viewer, never()).getEnderChest();
    }

    @Test
    void anOccupiedShulkerMergesOnlyExactStacksAndAccountsForInteriorGaps() {
        var sample = limited(Material.STONE, 40, 64);
        var matching = limited(Material.STONE, 57, 64);
        var other = limited(Material.STONE, 1, 64);
        when(sample.isSimilar(matching)).thenReturn(true);
        var contents = new ItemStack[27];
        java.util.Arrays.fill(contents, other);
        contents[13] = matching;
        var full = box(Material.BLACK_SHULKER_BOX, "Full", contents);
        prepare(full);
        when(inventory.getItemInMainHand()).thenReturn(sample);
        assertEquals("Room for 7 · Holding 40 · Left over 33\nOffhand · Full · Room 7",
                plain.serialize(PackedLocator.room(viewer)));
        var empty = item(Material.AIR, 0);
        when(empty.isEmpty()).thenReturn(true);
        contents[18] = empty;
        assertEquals(71, PackingSpace.remaining(sample, full, List.of(contents)));
        assertEquals(0, PackingSpace.remaining(sample, full, java.util.Collections.nCopies(28, other)));
        verify(matching, never()).setAmount(anyInt());
    }

    @Test
    void malformedConcealedAndNestedContentsCannotLeakIntoARoomEstimate() {
        var sample = limited(Material.STONE, 10, 64);
        var hidden = limited(Material.TORCH, 1, 64);
        var bees = limited(Material.BEE_NEST, 1, 64);
        var nested = box(Material.BUNDLE, "Nested");
        components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
        components.when(() -> ItemComponents.specialBundleWeight(bees)).thenReturn(true);
        components.when(() -> ItemComponents.specialBundleWeight(nested)).thenReturn(true);
        storage[1] = box(Material.BUNDLE, "Secret", hidden);
        storage[2] = box(Material.BUNDLE, "Bees", bees);
        storage[3] = box(Material.BUNDLE, "Double", nested);
        storage[4] = box(Material.BUNDLE, "Bad", limited(Material.STONE, 1, 0));
        storage[5] = item(Material.BLUE_SHULKER_BOX, 1);
        components.when(() -> ItemComponents.packedContents(storage[5])).thenReturn(null);
        prepare(box(Material.SHULKER_BOX, "Hidden", hidden));
        when(inventory.getItemInMainHand()).thenReturn(sample);
        assertEquals("No known room in carried boxes or bundles.", plain.serialize(PackedLocator.room(viewer)));
        components.verify(() -> ItemComponents.customName(any()), never());
        components.verify(() -> ItemComponents.packedContents(nested), never());
        components.when(() -> ItemComponents.hidesName(sample)).thenReturn(true);
        assertTrue(plain.serialize(PackedLocator.room(viewer)).startsWith("Hold a visible"));
        when(inventory.getItemInMainHand()).thenReturn(nested);
        assertTrue(plain.serialize(PackedLocator.room(viewer)).startsWith("Hold a visible"));
        verify(inventory).getStorageContents();
    }

    @Test
    void partialBundleSpaceUsesExactFractionsForCustomStackLimits() {
        var sample = limited(Material.BRICK, 10, 30);
        var pouch = box(Material.BUNDLE, "Pouch");
        var pieces = List.of(limited(Material.DIRT, 2, 5), limited(Material.COBBLESTONE, 1, 3));
        assertEquals(8, PackingSpace.remaining(sample, pouch, pieces));
        assertEquals(0, PackingSpace.remaining(sample, pouch, List.of(limited(Material.SNOWBALL, 16, 16))));
        components.when(() -> ItemComponents.specialBundleWeight(sample)).thenReturn(true);
        assertEquals(0, PackingSpace.remaining(sample, pouch, List.of()));
    }

    @Test
    void hiddenActivityDoesNotInspectAnyInventory() {
        when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
        HologramGroup.ACTIVITY.setHidden(viewer, true);
        try {
            assertTrue(plain.serialize(PackedLocator.locate(viewer, "lv", "stone", null)).contains("Show holograms"));
            assertTrue(plain.serialize(PackedLocator.room(viewer)).contains("Show holograms"));
            verify(viewer, never()).getInventory();
        } finally {
            HologramGroup.clear();
        }
    }
}
