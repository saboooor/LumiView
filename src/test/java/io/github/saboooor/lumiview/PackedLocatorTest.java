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

    @Test
    void hiddenActivityDoesNotInspectAnyInventory() {
        when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
        HologramGroup.ACTIVITY.setHidden(viewer, true);
        try {
            assertTrue(plain.serialize(PackedLocator.locate(viewer, "lv", "stone", null)).contains("Show holograms"));
            verify(viewer, never()).getInventory();
        } finally {
            HologramGroup.clear();
        }
    }
}
