package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.block.Crafter;
import org.bukkit.inventory.Inventory;
import org.bukkit.loot.LootTable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CrafterStatusTest {
    private final Inventory inventory = mock(Inventory.class);
    private final Crafter crafter = mock(Crafter.class);

    @BeforeEach
    void setup() {
        when(inventory.getHolder(false)).thenReturn(crafter);
    }

    @Test
    void followsSlotTogglesAndPowerWithoutReadingItems() {
        assertNull(WorkstationLabels.crafterStatus(inventory));
        when(crafter.isSlotDisabled(0)).thenReturn(true);
        when(crafter.isSlotDisabled(8)).thenReturn(true);
        Component seven = WorkstationLabels.crafterStatus(inventory);
        assertEquals(Component.text("7/9 enabled", NamedTextColor.AQUA), seven);
        assertSame(seven, WorkstationLabels.crafterStatus(inventory));
        when(crafter.isTriggered()).thenReturn(true);
        assertEquals(seven.append(Component.text(" · Powered", NamedTextColor.GOLD)),
                WorkstationLabels.crafterStatus(inventory));
        when(crafter.isSlotDisabled(anyInt())).thenReturn(false);
        assertEquals(Component.text("9/9 enabled", NamedTextColor.AQUA)
                .append(Component.text(" · Powered", NamedTextColor.GOLD)), WorkstationLabels.crafterStatus(inventory));
        when(crafter.isTriggered()).thenReturn(false);
        assertNull(WorkstationLabels.crafterStatus(inventory));
        verify(inventory, never()).getItem(anyInt());
        verify(crafter, never()).setSlotDisabled(anyInt(), anyBoolean());
    }

    @Test
    void highlightsACompletelyDisabledGrid() {
        when(crafter.isSlotDisabled(anyInt())).thenReturn(true);
        assertEquals(Component.text("0/9 enabled", NamedTextColor.RED), WorkstationLabels.crafterStatus(inventory));
        verify(crafter, times(9)).isSlotDisabled(anyInt());
    }

    @Test
    void suppressesVirtualLockedAndUnopenedLootMenusBeforeCheckingSlots() {
        when(inventory.getHolder(false)).thenReturn(null, crafter);
        when(crafter.isLocked()).thenReturn(true, false);
        when(crafter.getLootTable()).thenReturn(mock(LootTable.class));
        for (int i = 0; i < 3; i++) assertNull(WorkstationLabels.crafterStatus(inventory));
        verify(crafter, never()).isSlotDisabled(anyInt());
        verify(crafter, never()).isTriggered();
    }
}
