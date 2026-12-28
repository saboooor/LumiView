package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.destroystokyo.paper.ClientOption;
import io.papermc.paper.datacomponent.item.WritableBookContent;
import io.papermc.paper.text.Filtered;
import java.util.AbstractList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ShelfSearchTest extends ItemComponentFixture {
    private final WritableBookContent draft = mock(WritableBookContent.class);
    private final ItemStack book = mock(ItemStack.class);
    private final ItemStack target = mock(ItemStack.class);
    private final Player reader = mock(Player.class);

    @Test
    void aTypedPhraseMatchesVisibleNamesOrMaterialsWithoutInterpretingListSyntax() {
        assertNull(ShelfSearch.phrase("  ____   "));
        when(target.getType()).thenReturn(Material.STRIPPED_DARK_OAK_LOG);
        assertTrue(ShelfSearch.phrase("  OaK_LOG  ").matches(target));
        var name = Component.text("64x Backup ").append(Component.text("Pick"));
        components.when(() -> ItemComponents.customName(target)).thenReturn(name);
        assertTrue(ShelfSearch.phrase("backup PICK").matches(target));
        assertFalse(ShelfSearch.phrase("5x backup pick").matches(target));
        assertFalse(ShelfSearch.phrase("?backup pick").matches(target));
        components.when(() -> ItemComponents.hidesName(target)).thenReturn(true);
        assertFalse(ShelfSearch.phrase("backup pick").matches(target));
        assertFalse(ShelfSearch.phrase("oak log").matches(target));
    }

    @BeforeEach
    void setup() {
        when(book.getType()).thenReturn(Material.WRITABLE_BOOK);
        components.when(() -> ItemComponents.draft(book)).thenReturn(draft);
    }

    private void firstPage(String value) {
        when(draft.pages()).thenReturn(new AbstractList<>() {
            @Override public int size() { return 100; }
            @Override public Filtered<String> get(int index) {
                assertEquals(0, index);
                return Filtered.of(value, null);
            }
        });
    }

    @Test
    void eachReaderSearchesAndDisplaysOnlyTheTextTheyWouldRead() {
        when(draft.pages()).thenReturn(List.of(Filtered.of("?iron", "?2x copper")));
        when(reader.getClientOption(ClientOption.TEXT_FILTERING_ENABLED)).thenReturn(true, false, true);
        assertEquals(List.of(new ShelfSearch.Term("copper", 2)), ShelfSearch.from(reader, book).terms());
        assertEquals(List.of(new ShelfSearch.Term("iron", 0)), ShelfSearch.from(reader, book).terms());
        when(draft.pages()).thenReturn(List.of(Filtered.of("?iron", "")));
        assertTrue(ShelfSearch.from(reader, book).terms().isEmpty());
        verify(book, never()).setItemMeta(any());
    }

    @Test
    void onlyMissingPhrasesRemainInOrderWithoutChangingTheFullShoppingList() {
        var inventory = mock(PlayerInventory.class);
        firstPage("?64x iron ingot\n?iron\n?book\n?apple");
        var search = ShelfSearch.from(reader, book);
        when(target.getType()).thenReturn(Material.IRON_INGOT);
        when(target.getAmount()).thenReturn(32);
        when(inventory.getHeldItemSlot()).thenReturn(1);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{target, book, null, target});
        var reduced = search.missing(inventory);
        assertEquals(List.of("book", "apple"), reduced.terms().stream().map(ShelfSearch.Term::phrase).toList());
        assertTrue(search.matches(target));
        assertFalse(reduced.matches(target));
        components.when(() -> ItemComponents.hidesName(target)).thenReturn(true);
        assertSame(search, search.missing(inventory));
        verify(book, never()).getAmount();
        verify(inventory, never()).getArmorContents();
        verify(inventory, never()).getItemInOffHand();
    }

    @Test
    void searchesOnlyExplicitFirstPageLinesAndTreatsMaterialIdsLikeWords() {
        firstPage("note ?iron\n ?Oak_Log \r\n? oak log\n?\n?  \n?pick");
        var search = ShelfSearch.from(reader, book);
        assertEquals(List.of("oak log", "pick"), search.terms().stream().map(ShelfSearch.Term::phrase).toList());
        when(target.getType()).thenReturn(Material.OAK_LOG, Material.IRON_INGOT, Material.DIAMOND_PICKAXE);
        assertTrue(search.matches(target));
        assertFalse(search.matches(target));
        assertTrue(search.matches(target));
        verify(book, never()).getItemMeta();
        verify(draft).pages();
        verifyNoInteractions(reader);
    }

    @Test
    void continueOnlyAtTheEndOfAListPageUsingEachReadersFilteredText() {
        when(draft.pages()).thenReturn(List.of(
                Filtered.of("?raw one", "?2x =stone\n +page  \r\n  "),
                Filtered.of("?raw two", "?8x minecraft:stone\n?Backup Pick\r\n+page"),
                Filtered.of("?4x oak_log\n+page", "?3x =torch"),
                Filtered.of("?private", null)));
        when(reader.getClientOption(ClientOption.TEXT_FILTERING_ENABLED)).thenReturn(true);
        assertEquals(List.of(new ShelfSearch.Term("=stone", 2), new ShelfSearch.Term("backup pick", 0),
                new ShelfSearch.Term("=torch", 3)), ShelfSearch.from(reader, book).terms());
        when(reader.getClientOption(ClientOption.TEXT_FILTERING_ENABLED)).thenReturn(false);
        assertEquals(List.of(new ShelfSearch.Term("raw one", 0)), ShelfSearch.from(reader, book).terms());
        verify(book, never()).setItemMeta(any());
    }

    @Test
    void notesEmptyPagesAndTruncatedContentsNeverEnableLaterPages() {
        for (String page : List.of("Notes\n+page", "? \n+page", "?a\n+page\nnotes", "?a\n+page notes",
                "?a\n?+page", "?a\n+page" + " ".repeat(1024))) {
            firstPage(page);
            assertNotNull(ShelfSearch.from(reader, book));
        }
        when(draft.pages()).thenReturn(List.of(Filtered.of("?a\n+page", null), Filtered.of("\n+page", null),
                Filtered.of("?private", null)));
        assertEquals(List.of(new ShelfSearch.Term("a", 0)), ShelfSearch.from(reader, book).terms());
    }

    @Test
    void neverReadBeyondTwelvePagesOrTwelveDistinctTerms() {
        for (boolean duplicates : List.of(true, false)) {
            when(draft.pages()).thenReturn(new AbstractList<>() {
                @Override public int size() { return 100; }
                @Override public Filtered<String> get(int page) {
                    assertTrue(page < (duplicates ? 12 : 2));
                    var entries = duplicates ? "?a" : IntStream.range(0, 6).mapToObj(i -> "?" + page + "-" + i)
                            .collect(Collectors.joining("\n"));
                    return Filtered.of(entries + "\n+page", null);
                }
            });
            assertEquals(duplicates ? 1 : 12, ShelfSearch.from(reader, book).terms().size());
        }
    }

    @Test
    void observesEditsAndHonorsTheWritablePageLengthLimitOnOversizedComponents() {
        firstPage("?iron\n" + "x".repeat(1017) + "\n?hidden");
        assertEquals(List.of(new ShelfSearch.Term("iron", 0)), ShelfSearch.from(reader, book).terms());
        firstPage("?apple");
        assertEquals(List.of(new ShelfSearch.Term("apple", 0)), ShelfSearch.from(reader, book).terms());
        verify(book, never()).getItemMeta();
    }

    @Test
    void quantityPrefixesLeaveThePhraseAvailableForSingleShelfAndBoxMatches() {
        firstPage("?64X  Oak_Log\n?16× iron\n?oak log\n?2x IRON\n?Backup Pick");
        var search = ShelfSearch.from(reader, book);
        assertEquals(List.of(new ShelfSearch.Term("oak log", 64), new ShelfSearch.Term("iron", 16),
                new ShelfSearch.Term("backup pick", 0)), search.terms());
        when(target.getType()).thenReturn(Material.OAK_LOG, Material.IRON_NUGGET, Material.STONE);
        assertTrue(search.matches(target));
        assertTrue(search.matches(target));
        assertFalse(search.matches(target));
        verify(target, never()).getAmount();
        verify(draft).pages();
    }

    @Test
    void exactMaterialSelectorsExcludeLongerIdsAndMisleadingNamesFromLooseAndPackedCounts() {
        var stone = mock(ItemStack.class);
        when(stone.getType()).thenReturn(Material.STONE);
        when(stone.getAmount()).thenReturn(3);
        components.when(() -> ItemComponents.customName(stone)).thenReturn(Component.text("Building supplies"));
        when(target.getType()).thenReturn(Material.REDSTONE);
        when(target.getAmount()).thenReturn(12);
        var dirt = mock(ItemStack.class);
        when(dirt.getType()).thenReturn(Material.DIRT);
        when(dirt.getAmount()).thenReturn(7);
        components.when(() -> ItemComponents.customName(dirt)).thenReturn(Component.text("Stone"));

        var search = ShelfSearch.list(book, "?4x =STONE\n?1x minecraft:stone\n?stone");
        assertEquals(List.of(new ShelfSearch.Term("=stone", 4), new ShelfSearch.Term("stone", 0)), search.terms());
        assertArrayEquals(new long[]{3, 22}, search.packed(List.of(stone, target, dirt)));
        var inventory = mock(PlayerInventory.class);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{book, target, dirt, stone});
        var missing = search.missing(inventory);
        assertNotNull(missing);
        assertTrue(missing.matches(stone));
        assertFalse(missing.matches(target));
        assertFalse(missing.matches(dirt));
        components.when(() -> ItemComponents.hidesName(stone)).thenReturn(true);
        assertFalse(missing.matches(stone));
        assertArrayEquals(new long[]{0, 19}, search.onHand(inventory));
    }

    @Test
    void exactOnlySearchesSkipNameConversionButStillCheckVisibility() {
        when(target.getType()).thenReturn(Material.STONE);
        when(target.getAmount()).thenReturn(8);
        var list = ShelfSearch.list(book, "?64x =stone\n?2x minecraft:torch");
        assertArrayEquals(new long[]{8, 0}, list.packed(List.of(target)));
        assertTrue(list.matches(target));
        assertFalse(ShelfSearch.phrase("=torch").matches(target));
        components.verify(() -> ItemComponents.customName(target), never());
        components.when(() -> ItemComponents.hidesName(target)).thenReturn(true);
        assertFalse(list.matches(target));
        assertArrayEquals(new long[]{0, 0}, list.packed(List.of(target)));
        components.verify(() -> ItemComponents.customName(target), never());
    }

    @Test
    void removingACompletedNameGoalLeavesAMaterialOnlySearch() {
        var inventory = mock(PlayerInventory.class);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{book, target});
        when(target.getType()).thenReturn(Material.STONE);
        when(target.getAmount()).thenReturn(4);
        components.when(() -> ItemComponents.customName(target)).thenReturn(Component.text("Replacement"));
        var mixed = ShelfSearch.list(book, "?5x =stone\n?replacement");
        var missing = mixed.missing(inventory);
        assertNotNull(missing);
        assertTrue(missing.matches(target));
        components.verify(() -> ItemComponents.customName(target));
    }

    @Test
    void typedAndWrittenExactSelectorsAcceptTheSameItemIds() {
        when(target.getType()).thenReturn(Material.OAK_LOG);
        for (String input : List.of("=oak log", "= Oak_Log", "minecraft:oak_log", "=minecraft:OAK_LOG")) {
            assertTrue(ShelfSearch.phrase(input).matches(target), input);
            assertTrue(ShelfSearch.list(book, "?" + input).matches(target), input);
        }
        assertFalse(ShelfSearch.phrase("=log").matches(target));
        assertFalse(ShelfSearch.phrase("=oak").matches(target));
        assertNull(ShelfSearch.phrase("=  "));
        assertTrue(ShelfSearch.list(book, "?=\n?minecraft:").terms().isEmpty());
    }

    @Test
    void exactIdsRejectInvalidNamespacesAndUnicodeButNamesStillMatch() {
        assertNull(ShelfSearch.phrase("minecraft:minecraft:oak_log"));
        assertNull(ShelfSearch.phrase("=oaK_log"));
        var list = ShelfSearch.list(book, "?2X =oaK_log\n?3X =OAK_LOG\n?4× Café");
        assertEquals(List.of(new ShelfSearch.Term("=oak log", 3), new ShelfSearch.Term("café", 4)), list.terms());
        when(target.getType()).thenReturn(Material.STONE);
        components.when(() -> ItemComponents.customName(target)).thenReturn(Component.text("Mon CAFÉ"));
        assertTrue(list.matches(target));
    }

    @Test
    void nonQuantitiesRemainLiteralAndLargeDigitsCannotOverflow() {
        var search = ShelfSearch.list(book, "?0x glass\n?16x\n?64x64 map\n?999999999999999999999x brick\n?999999999x red wool");
        assertEquals(List.of(new ShelfSearch.Term("0x glass", 0), new ShelfSearch.Term("16x", 0),
                new ShelfSearch.Term("64x64 map", 0), new ShelfSearch.Term("999999999999999999999x brick", 0),
                new ShelfSearch.Term("red wool", 999999999)), search.terms());
    }

    @Test
    void capsDistinctPhrasesAndMatchesLiteralPunctuationWithoutReadingPreviewPages() {
        firstPage("?*\n?*\n" + IntStream.range(0, 20)
                .mapToObj(index -> "?item" + index).collect(Collectors.joining("\n")));
        var search = ShelfSearch.from(reader, book);
        assertEquals(12, search.terms().size());
        assertEquals("item10", search.terms().getLast().phrase());
        when(target.getType()).thenReturn(Material.WRITABLE_BOOK);
        components.when(() -> ItemComponents.customName(target)).thenReturn(Component.text("My diary"), Component.text("* Important"));
        assertFalse(search.matches(target));
        assertTrue(search.matches(target));
        verify(target, never()).getItemMeta();
        verify(target, never()).hasItemMeta();
    }

    @Test
    void stackNamesAndHiddenFlagsAreNeverCachedByMaterial() {
        firstPage("?copper\n?spare");
        var search = ShelfSearch.from(reader, book);
        when(target.getType()).thenReturn(Material.DIAMOND_AXE);
        components.when(() -> ItemComponents.customName(target)).thenReturn(Component.text("Spare"), null,
                Component.text("Spare"));
        components.when(() -> ItemComponents.hidesName(target)).thenReturn(false, false, true, false);
        assertTrue(search.matches(target));
        assertFalse(search.matches(target));
        assertFalse(search.matches(target));
        assertTrue(search.matches(target));
    }

    @Test
    void comparingAPackedSampleDoesNotMaterializeItsInventoryOrTooltip() {
        when(book.getType()).thenReturn(Material.BLUE_SHULKER_BOX);
        when(book.isSimilar(target)).thenReturn(true);
        assertTrue(ShelfSearch.from(reader, book).matches(target));
        verify(book, never()).getItemMeta();
        verify(book, never()).hasItemMeta();
        components.verify(() -> ItemComponents.customName(book), never());
        verifyNoInteractions(target);
    }

    @Test
    void aDraftWithRemovedContentStillWorksAsAnExactSample() {
        components.when(() -> ItemComponents.draft(book)).thenReturn(null);
        when(book.isSimilar(target)).thenReturn(true);
        assertTrue(ShelfSearch.from(reader, book).matches(target));
        verify(book, never()).getItemMeta();
    }

    @Test
    void hiddenSignedEmptyAndOrdinaryBooksDoNotStartAList() {
        components.when(() -> ItemComponents.hidesName(book)).thenReturn(true, false);
        assertNull(ShelfSearch.from(reader, book));
        when(book.getType()).thenReturn(Material.WRITTEN_BOOK, Material.WRITABLE_BOOK);
        when(book.isSimilar(target)).thenReturn(true);
        assertTrue(ShelfSearch.from(reader, book).matches(target));
        components.verify(() -> ItemComponents.draft(book), never());
        when(draft.pages()).thenReturn(List.of());
        assertTrue(ShelfSearch.from(reader, book).matches(target));
        firstPage("?  \nNo queries\n?\n");
        assertTrue(ShelfSearch.from(reader, book).matches(target));
        verify(book, times(3)).isSimilar(target);
        verifyNoInteractions(target);
    }
}
