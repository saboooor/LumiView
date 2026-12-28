package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.bukkit.block.Container;
import org.bukkit.block.Dispenser;
import org.bukkit.block.Dropper;
import org.bukkit.block.Hopper;
import org.bukkit.inventory.Inventory;
import org.bukkit.loot.LootTable;
import org.bukkit.loot.Lootable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class StorageMenuPreviewTest {
    @Test
    void hopperRowCoversItsFiveSlotsWithinOneBlock() {
        var slots = WorkstationLabels.layoutFor("HOPPER");
        assertEquals(5, slots.size());
        for (int i = 0; i < slots.size(); i++) {
            var item = slots.get(i);
            assertEquals(i, item.slot());
            assertFalse(item.flat());
            assertTrue(item.dy() > 1);
            assertEquals(0, item.dz());
            assertTrue(Math.abs(item.dx()) + item.scale() / 2 < .5);
            if (i > 0) assertTrue(item.dx() - slots.get(i - 1).dx() >= item.scale());
        }
        assertEquals(0, slots.get(2).dx());
    }

    @ParameterizedTest
    @ValueSource(strings = {"DISPENSER", "DROPPER"})
    void usesTheNineRealStorageSlotsAndNoCraftingResult(String type) {
        var slots = WorkstationLabels.layoutFor(type);
        assertSame(WorkstationLabels.layoutFor("CRAFTER"), slots);
        assertEquals(9, slots.size());
        for (int i = 0; i < 9; i++) {
            assertEquals(i, slots.get(i).slot());
            assertTrue(slots.get(i).flat());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"HOPPER", "DISPENSER", "DROPPER"})
    void previewsOnlyTheMatchingUnlockedPhysicalBlockAfterLootIsClaimed(String type) {
        Inventory top = mock(Inventory.class);
        Container container = switch (type) {
            case "HOPPER" -> mock(Hopper.class);
            case "DISPENSER" -> mock(Dispenser.class);
            default -> mock(Dropper.class);
        };
        when(container.getInventory()).thenReturn(top);
        assertFalse(WorkstationLabels.canPreviewStorage(top, type, null));
        assertFalse(WorkstationLabels.canPreviewStorage(top, type, container));
        when(container.isPlaced()).thenReturn(true);
        var different = type.equals("HOPPER") ? "DROPPER" : "HOPPER";
        assertFalse(WorkstationLabels.canPreviewStorage(top, different, container));
        when(container.isLocked()).thenReturn(true, false);
        assertFalse(WorkstationLabels.canPreviewStorage(top, type, container));
        LootTable table = mock(LootTable.class);
        when(((Lootable) container).getLootTable()).thenReturn(table).thenReturn(null);
        assertFalse(WorkstationLabels.canPreviewStorage(top, type, container));
        assertTrue(WorkstationLabels.canPreviewStorage(top, type, container));
        when(container.getInventory()).thenReturn(mock(Inventory.class));
        assertFalse(WorkstationLabels.canPreviewStorage(top, type, container));
        verify(top, never()).getItem(anyInt());
    }

    @Test
    void ordinaryWorkbenchesRequireNoStorageHolderOrSlotReads() {
        Inventory top = mock(Inventory.class);
        assertTrue(WorkstationLabels.canPreviewStorage(top, "WORKBENCH", null));
        verifyNoInteractions(top);
    }
}
