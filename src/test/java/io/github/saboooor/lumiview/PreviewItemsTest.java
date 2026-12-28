package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Arrays;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

class PreviewItemsTest {
    private ItemStack item(String identity) {
        ItemStack stack = mock(ItemStack.class, identity);
        when(stack.isSimilar(any())).thenAnswer(call ->
                mockingDetails(call.getArgument(0)).getMockCreationSettings().getMockName().toString().equals(identity));
        when(stack.clone()).thenAnswer(call -> mock(ItemStack.class, identity + " preview"));
        return stack;
    }

    @Test
    void skipsEmptySlotsAndDuplicateStacksWithoutChangingSource() {
        ItemStack diamond = item("diamond");
        ItemStack duplicate = item("diamond");
        ItemStack gold = item("gold");
        ItemStack air = item("air");
        when(air.isEmpty()).thenReturn(true);

        List<ItemStack> preview = PreviewItems.select(Arrays.asList(null, air, diamond, duplicate, gold), 0);

        assertEquals(2, preview.size());
        verify(diamond).clone();
        verify(gold).clone();
        verify(duplicate, never()).clone();
        verify(diamond, never()).setAmount(anyInt());
        preview.forEach(stack -> verify(stack).setAmount(1));
    }

    @Test
    void pagesWrapOnUniqueMetadataAndLeaveTheLastSlotsEmpty() {
        var a = item("plain");
        var more = item("plain");
        var b = item("named");
        var c = item("enchanted");
        var d = item("last");
        var empty = item("empty");
        when(empty.isEmpty()).thenReturn(true);
        when(a.getAmount()).thenReturn(17);
        when(more.getAmount()).thenReturn(31);
        when(b.getAmount()).thenReturn(2);
        when(c.getAmount()).thenReturn(1);
        when(d.getAmount()).thenReturn(10);
        var plain = item("plain");
        var named = item("named preview");
        var enchanted = item("enchanted preview");
        var last = item("last preview");
        when(a.clone()).thenReturn(plain);
        when(b.clone()).thenReturn(named);
        when(c.clone()).thenReturn(enchanted);
        when(d.clone()).thenReturn(last);
        when(a.asOne()).thenReturn(plain);
        when(more.asOne()).thenReturn(plain);
        for (ItemStack stack : List.of(b, c, d)) when(stack.asOne()).thenReturn(stack);
        var contents = Arrays.asList(a, empty, null, b, c, d, more);
        assertEquals(List.of(last), PreviewItems.page(contents, 1, 3, 0));
        assertEquals(List.of(plain, named, enchanted), PreviewItems.page(contents, 2, 3, 0));
        assertEquals(List.of(last), PreviewItems.page(contents, Long.MAX_VALUE, 3, 0));
        assertTrue(PreviewItems.page(List.of(), 1, 6, 3).isEmpty());
        assertEquals(48, PreviewItems.total(contents, plain));
        assertEquals(10, PreviewItems.total(contents, d));
        verify(a, never()).setAmount(anyInt());
        verify(more, never()).setAmount(anyInt());
        verify(empty, never()).asOne();
    }

    @Test
    void rotationCopiesOnlyTheVisibleSlotsWhenEachMaterialHasOneVariant() {
        var items = List.of(item("stone"), item("iron"), item("gold"), item("coal"), item("iron"));
        var types = List.of(Material.STONE, Material.IRON_INGOT, Material.GOLD_INGOT, Material.COAL, Material.IRON_INGOT);
        for (int i = 0; i < items.size(); i++) {
            when(items.get(i).getType()).thenReturn(types.get(i));
            when(items.get(i).getAmount()).thenReturn(i + 1);
        }
        var page = PreviewItems.page(items, 1, 3, 0);
        assertEquals(1, page.size());
        assertNotSame(items.get(3), page.getFirst());
        verify(page.getFirst()).setAmount(1);
        for (int i = 0; i < items.size(); i++) {
            verify(items.get(i), never()).asOne();
            verify(items.get(i), times(i == 3 ? 1 : 0)).clone();
            verify(items.get(i), never()).setAmount(anyInt());
        }
    }

    @Test
    void interleavedMaterialsKeepTheirFirstOccurrenceOrderAcrossVariantBoundaries() {
        var named = item("marked");
        var extra = item("more marked");
        var other = item("another mark");
        var plain = item("stone");
        var paper = item("paper");
        for (var source : List.of(named, extra, other, paper)) when(source.getType()).thenReturn(Material.PAPER);
        when(plain.getType()).thenReturn(Material.STONE);
        when(named.getAmount()).thenReturn(1);
        when(extra.getAmount()).thenReturn(32);
        when(extra.asOne()).thenReturn(named);
        when(other.getAmount()).thenReturn(1);
        when(paper.getAmount()).thenReturn(1);
        var contents = List.of(named, plain, paper, extra, other, plain, extra);
        var page = PreviewItems.page(contents, 2, 6, 3);
        assertEquals(1, page.size());
        verify(other).clone();
        verify(other, never()).asOne();
        verify(named, never()).asOne();
        verify(plain, never()).asOne();
        verify(extra, never()).clone();
    }

    @Test
    void scansRepeatedStacksUpToTheLastVisibleSlot() {
        var contents = new ItemStack[54];
        var first = item("first");
        Arrays.fill(contents, first);
        contents[48] = item("first");
        contents[49] = item("different metadata");
        contents[50] = item("third");
        contents[51] = item("unused");

        assertEquals(3, PreviewItems.select(Arrays.asList(contents), 0).size());
        verify(first, never()).isSimilar(same(first));
        verify(first).isSimilar(contents[48]);
        verify(first).clone();
        verify(contents[48], never()).clone();
        verifyNoInteractions(contents[51]);
    }

    @Test
    void twoShelvesShowSixDistinctItemsAcrossDuplicateFilledInventory() {
        ItemStack a = item("a"), b = item("b"), c = item("c");
        ItemStack d = item("d"), e = item("e"), f = item("f"), g = item("g");
        ItemStack[] contents = {a, item("a"), b, c, item("b"), d, e, f, g};

        assertEquals(3, PreviewItems.select(Arrays.asList(contents), 0).size());
        verify(a).clone();
        verify(b).clone();
        verify(c).clone();
        verify(d, never()).clone();
        assertEquals(3, PreviewItems.select(Arrays.asList(contents), 3).size());
        verify(d).clone();
        verify(e).clone();
        verify(f).clone();
        verify(g, never()).clone();
    }

    @Test
    void keepsDifferentMetadataAndLeavesUnusedSecondShelfSlotsEmpty() {
        ItemStack[] contents = {item("plain sword"), item("named sword"), item("enchanted sword"), item("apple")};
        assertEquals(3, PreviewItems.select(Arrays.asList(contents), 0).size());
        assertEquals(1, PreviewItems.select(Arrays.asList(contents), 3).size());
        assertTrue(PreviewItems.select(List.of(contents[0]), 3).isEmpty());
        assertTrue(PreviewItems.select(List.of(), 0).isEmpty());
    }

    @Test
    void countsOnlyMatchingMetadataAcrossTheWholeDoubleChest() {
        ItemStack plain = item("diamond"), named = item("named diamond"), more = item("diamond");
        when(plain.getAmount()).thenReturn(64);
        when(named.getAmount()).thenReturn(32);
        when(more.getAmount()).thenReturn(57);
        ItemStack[] contents = new ItemStack[54];
        contents[0] = item("a");
        contents[1] = item("b");
        contents[2] = item("c");
        contents[3] = plain;
        contents[4] = named;
        contents[5] = item("d");
        contents[53] = more;

        assertEquals(121, PreviewItems.total(Arrays.asList(contents), item("diamond")));
        verify(plain, never()).clone();
        verify(plain, never()).setAmount(anyInt());
        verify(more, never()).clone();
        verify(named, never()).clone();
        assertEquals(32, PreviewItems.total(Arrays.asList(contents), item("named diamond")));
        assertEquals(0, PreviewItems.total(List.of(plain, more), named));
    }
}
