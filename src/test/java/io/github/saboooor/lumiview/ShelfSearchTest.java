package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.WritableBookMeta;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ShelfSearchTest {
    private final WritableBookMeta meta = mock(WritableBookMeta.class);
    private final ItemStack book = mock(ItemStack.class);
    private final ItemStack target = mock(ItemStack.class);

    @BeforeEach
    void setup() {
        when(book.getType()).thenReturn(Material.WRITABLE_BOOK);
        when(book.hasItemMeta()).thenReturn(true);
        when(book.getItemMeta()).thenReturn(meta);
        when(meta.getPageCount()).thenReturn(2);
    }

    @Test
    void searchesOnlyExplicitFirstPageLinesAndTreatsMaterialIdsLikeWords() {
        when(meta.getPage(1)).thenReturn("note ?iron\n ?Oak_Log \r\n? oak log\n?\n?  \n?pick");
        var search = ShelfSearch.from(book);
        assertEquals(List.of("oak log", "pick"), search.terms());
        when(target.getType()).thenReturn(Material.OAK_LOG, Material.IRON_INGOT, Material.DIAMOND_PICKAXE);
        assertTrue(search.matches(target));
        assertFalse(search.matches(target));
        assertTrue(search.matches(target));
        verify(meta, never()).getPages();
        verify(meta, never()).getPage(2);
    }

    @Test
    void capsDistinctPhrasesAndMatchesLiteralPunctuationWithoutReadingPreviewPages() {
        when(meta.getPage(1)).thenReturn("?*\n?*\n" + IntStream.range(0, 20)
                .mapToObj(index -> "?item" + index).collect(Collectors.joining("\n")));
        var search = ShelfSearch.from(book);
        assertEquals(12, search.terms().size());
        assertEquals("item10", search.terms().getLast());
        var preview = mock(WritableBookMeta.class);
        when(target.getType()).thenReturn(Material.WRITABLE_BOOK);
        when(target.hasItemMeta()).thenReturn(true);
        when(target.getItemMeta()).thenReturn(preview);
        when(preview.customName()).thenReturn(Component.text("My diary"), Component.text("* Important"));
        assertFalse(search.matches(target));
        assertTrue(search.matches(target));
        verify(preview, never()).getPages();
        verify(preview, never()).getPage(anyInt());
    }

    @Test
    void hiddenSignedEmptyAndOrdinaryBooksDoNotStartAList() {
        when(meta.isHideTooltip()).thenReturn(true, false);
        assertNull(ShelfSearch.from(book));
        when(book.getType()).thenReturn(Material.WRITTEN_BOOK, Material.WRITABLE_BOOK);
        when(book.isSimilar(target)).thenReturn(true);
        assertTrue(ShelfSearch.from(book).matches(target));
        when(meta.getPageCount()).thenReturn(0, 1);
        assertTrue(ShelfSearch.from(book).matches(target));
        verify(meta, never()).getPage(anyInt());
        when(meta.getPage(1)).thenReturn("?  \nNo queries\n?\n");
        assertTrue(ShelfSearch.from(book).matches(target));
        verify(book, times(3)).isSimilar(target);
        verifyNoInteractions(target);
    }
}
