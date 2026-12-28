package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.Test;

class DisplaySuppliesTest {
    private final PlayerInventory inventory = mock(PlayerInventory.class);

    private static ItemStack emeralds(int count) {
        var stack = mock(ItemStack.class);
        when(stack.getType()).thenReturn(Material.EMERALD);
        when(stack.getAmount()).thenReturn(count);
        when(stack.clone()).thenReturn(stack);
        return stack;
    }

    @Test
    void aWholeDisplayMustFitIncludingMixedStackLimits() {
        var single = emeralds(1);
        var half = emeralds(1);
        var third = emeralds(1);
        var sixth = emeralds(1);
        var small = emeralds(1);
        when(single.getMaxStackSize()).thenReturn(1);
        when(half.getMaxStackSize()).thenReturn(2);
        when(third.getMaxStackSize()).thenReturn(3);
        when(sixth.getMaxStackSize()).thenReturn(6);
        when(small.getMaxStackSize()).thenReturn(99);
        assertTrue(DisplaySupplies.fitsBundle(List.of(single)));
        assertFalse(DisplaySupplies.fitsBundle(List.of(single, small)));
        assertTrue(DisplaySupplies.fitsBundle(List.of(half, third, sixth)));
        assertFalse(DisplaySupplies.fitsBundle(List.of(half, third, sixth, small)));
        assertTrue(DisplaySupplies.fitsBundle(List.of(small, small, small, small)));
        assertFalse(DisplaySupplies.fitsBundle(List.of(small, small, small, small, small)));
        assertFalse(DisplaySupplies.fitsBundle(List.of()));
        when(small.getAmount()).thenReturn(2);
        assertFalse(DisplaySupplies.fitsBundle(List.of(small)));
    }

    @Test
    void repeatedPiecesShareAStackThenUseTheNextExactMatch() {
        var sample = emeralds(1);
        var pattern = new PlacedStack(List.of(sample, sample, sample), 270);
        var first = emeralds(2);
        var renamed = emeralds(16);
        var last = emeralds(5);
        var left = emeralds(4);
        when(last.asQuantity(4)).thenReturn(left);
        when(sample.isSimilar(first)).thenReturn(true);
        when(sample.isSimilar(last)).thenReturn(true);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{null, first, renamed, last});
        when(inventory.getItem(1)).thenReturn(first);
        when(inventory.getItem(3)).thenReturn(last);

        var plan = DisplaySupplies.plan(pattern, inventory);
        assertNotNull(plan);
        assertEquals(List.of(first, first, last), plan.display().items());
        assertEquals(270, plan.display().rotation());
        assertTrue(plan.available(inventory));
        verify(inventory, never()).setItem(anyInt(), any());
        when(inventory.getItem(3)).thenReturn(renamed);
        assertFalse(plan.available(inventory));
        when(inventory.getItem(3)).thenReturn(last);
        plan.spend(inventory);
        verify(inventory).setItem(1, null);
        verify(inventory, never()).setItem(eq(2), any());
        verify(inventory).setItem(3, left);
    }

    @Test
    void theSelectedSlotAndEquipmentAreNeverSpentToFillAShortage() {
        var sample = emeralds(1);
        var pattern = new PlacedStack(List.of(sample, sample));
        var selected = emeralds(4);
        var onlyOne = emeralds(1);
        when(sample.isSimilar(selected)).thenReturn(true);
        when(sample.isSimilar(onlyOne)).thenReturn(true);
        when(inventory.getHeldItemSlot()).thenReturn(1);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{onlyOne, selected, null});
        assertNull(DisplaySupplies.plan(pattern, inventory));
        verify(inventory, never()).getContents();
        verify(inventory, never()).getItemInOffHand();
        verify(inventory, never()).getArmorContents();
        verify(inventory, never()).setItem(anyInt(), any());
    }
}
