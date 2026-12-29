package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.destroystokyo.paper.ClientOption;
import io.papermc.paper.datacomponent.item.WritableBookContent;
import io.papermc.paper.text.Filtered;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.TradeSelectEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Merchant;
import org.bukkit.inventory.MerchantInventory;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.view.MerchantView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

class TradeNotesTest extends ItemComponentFixture {
    private final MobLabels labels = new MobLabels(mock(PacketHolograms.Sender.class), false, true);
    private final Player buyer = mock(Player.class);
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final ItemStack book = mock(ItemStack.class);
    private final Villager trader = mock(Villager.class);
    private final MerchantView view = mock(MerchantView.class);
    private final MerchantInventory window = mock(MerchantInventory.class);
    private final MerchantRecipe offer = mock(MerchantRecipe.class);
    private final ItemStack cost = item("emerald", 12);
    private final ItemStack price = item("emerald", 9);
    private final ItemStack extra = item("book", 1);
    private final ItemStack result = item("enchanted_book", 1);

    private static ItemStack item(String key, int amount) {
        var type = mock(Material.class);
        when(type.name()).thenReturn(key.toUpperCase(Locale.ROOT));
        when(type.translationKey()).thenReturn("item.minecraft." + key);
        var item = mock(ItemStack.class);
        when(item.getType()).thenReturn(type);
        when(item.getAmount()).thenReturn(amount);
        return item;
    }

    @BeforeEach
    void setup() {
        var world = mock(World.class);
        when(view.getPlayer()).thenReturn(buyer);
        when(view.getTopInventory()).thenReturn(window);
        when(view.getMerchant()).thenReturn(trader);
        when(window.getMerchant()).thenReturn(trader);
        when(buyer.getUniqueId()).thenReturn(UUID.randomUUID());
        when(buyer.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(book);
        when(book.getType()).thenReturn(Material.WRITABLE_BOOK);
        when(buyer.getWorld()).thenReturn(world);
        when(buyer.getEyeLocation()).thenReturn(new Location(world, 2, 65, 3));
        when(buyer.canSee(trader)).thenReturn(true);
        when(buyer.isChunkSent(0L)).thenReturn(true);
        when(trader.getUniqueId()).thenReturn(UUID.randomUUID());
        when(trader.getTrader()).thenReturn(buyer);
        when(trader.getWorld()).thenReturn(world);
        when(trader.getLocation()).thenAnswer(call -> new Location(world, 2, 64, 5));
        when(trader.isValid()).thenReturn(true);
        when(trader.isTrackedBy(buyer)).thenReturn(true);
        when(trader.getRecipeCount()).thenReturn(8);
        when(trader.getRecipe(anyInt())).thenReturn(offer);
        when(offer.getIngredients()).thenReturn(List.of(cost, extra));
        when(offer.getAdjustedIngredient1()).thenReturn(price);
        when(offer.getResult()).thenReturn(result);
        when(offer.getMaxUses()).thenReturn(12);
        when(offer.getUses()).thenReturn(2);
    }

    @AfterEach
    void clear() {
        HologramGroup.clear();
    }

    private void choose(int index) {
        labels.onTradeSelect(new TradeSelectEvent(view, index));
    }

    private void close() {
        labels.onTradeClose(new InventoryCloseEvent(view, InventoryCloseEvent.Reason.PLAYER));
    }

    private Component message() {
        var response = ArgumentCaptor.forClass(Component.class);
        verify(buyer).sendMessage(response.capture());
        return response.getValue();
    }

    private String received() {
        return PlainTextComponentSerializer.plainText().serialize(message());
    }

    @Test
    void ordersPriceEachSelectedRowIndependentlyWithItsOriginalDiscountYieldAndStock() {
        var draft = mock(WritableBookContent.class);
        components.when(() -> ItemComponents.draft(book)).thenReturn(draft);
        when(draft.pages()).thenReturn(List.of(Filtered.of("?91x enchanted_book",
                "?10x book\n?17x minecraft:enchanted_book\n?3x =enchanted_book")));
        when(buyer.getClientOption(ClientOption.TEXT_FILTERING_ENABLED)).thenReturn(true);
        when(result.getAmount()).thenReturn(4);
        choose(0);
        when(offer.getUses()).thenReturn(9);
        when(price.getAmount()).thenReturn(5);
        when(result.getAmount()).thenReturn(3);
        choose(1);
        when(offer.getUses()).thenReturn(12);
        choose(2);
        when(price.getAmount()).thenReturn(64);
        when(result.getAmount()).thenReturn(1);
        close();
        var text = message();
        var actions = text.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList();
        assertEquals(List.of(ClickEvent.copyToClipboard("?14x =emerald\n?2x =book"),
                ClickEvent.copyToClipboard("?45x =emerald\n?5x =book"),
                ClickEvent.copyToClipboard("?15x =emerald\n?3x =book")), actions);
        var lines = PlainTextComponentSerializer.plainText().serialize(text).lines().toList();
        assertTrue(lines.get(1).endsWith("10 left [Order 17 · 3 spare]"));
        assertTrue(lines.get(2).endsWith("3 left [Order 9/17]"));
        assertTrue(lines.get(3).endsWith("Sold out"));
        assertFalse(text.toString().contains("91x"));
        verify(inventory, never()).getStorageContents();
        verify(book, never()).setItemMeta(any());
    }

    @Test
    void aTradeOrderCombinesBothPricesAndHonorsTheFirstPageLimit() {
        var draft = mock(WritableBookContent.class);
        components.when(() -> ItemComponents.draft(book)).thenReturn(draft);
        when(draft.pages()).thenReturn(List.of(Filtered.of("?3x enchanted book\n+page", null),
                Filtered.of("?4x =bread", null)));
        var payment = price.getType();
        when(extra.getType()).thenReturn(payment);
        choose(0);
        var bread = item("bread", 2);
        when(offer.getResult()).thenReturn(bread);
        choose(1);
        close();
        var text = message();
        assertEquals(List.of(ClickEvent.copyToClipboard("?20x =emerald"), ClickEvent.copyToClipboard("?30x =emerald")),
                text.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList());
        assertTrue(PlainTextComponentSerializer.plainText().serialize(text).contains("[Order 3]"));
    }

    @Test
    void oversizeOrdersDoNotSuppressOrdinaryTradeQuotes() {
        var draft = mock(WritableBookContent.class);
        components.when(() -> ItemComponents.draft(book)).thenReturn(draft);
        when(draft.pages()).thenReturn(List.of(Filtered.of("?999999999x =enchanted_book", null)));
        when(offer.getMaxUses()).thenReturn(Integer.MAX_VALUE);
        choose(0);
        close();
        var text = message();
        assertEquals(1, text.children().stream().filter(c -> c.clickEvent() != null).count());
        assertTrue(PlainTextComponentSerializer.plainText().serialize(text).contains("[Copy list]"));
    }

    @Test
    void copiesOneOfEachAvailableQuoteWithDiscountsAndRefreshedIngredients() {
        choose(0);
        choose(1);
        when(price.getAmount()).thenReturn(5);
        when(offer.getIngredients()).thenReturn(List.of(cost));
        choose(0);
        when(offer.getUses()).thenReturn(12);
        choose(2);
        when(price.getAmount()).thenReturn(63);
        close();
        var copy = message().children().stream().filter(c -> c.clickEvent() != null).toList();
        assertEquals(1, copy.size());
        String list = "?14x =emerald\n?1x =book";
        assertEquals(ClickEvent.copyToClipboard(list), copy.getFirst().clickEvent());
        assertNotNull(copy.getFirst().hoverEvent());
        assertEquals(List.of(new ShelfSearch.Term("=emerald", 14), new ShelfSearch.Term("=book", 1)),
                ShelfSearch.list(book, list).terms());
        verify(book, never()).setItemMeta(any());
        verify(price, never()).effectiveName();
        verify(inventory, never()).getStorageContents();
    }

    @Test
    void theListDropsEvictedAndNewlyHiddenQuotesIncludingTheirSecondIngredients() {
        choose(0);
        choose(1);
        when(offer.getIngredients()).thenReturn(List.of(cost));
        for (int slot = 2; slot < 6; slot++) choose(slot);
        components.when(() -> ItemComponents.hidesName(result)).thenReturn(true);
        choose(1);
        close();
        var clicks = message().children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList();
        assertEquals(List.of(ClickEvent.copyToClipboard("?36x =emerald")), clicks);
    }

    @Test
    void soldOutQuotesDoNotOfferAnEmptyShoppingList() {
        when(offer.getUses()).thenReturn(12);
        choose(0);
        close();
        assertTrue(message().children().stream().noneMatch(c -> c.clickEvent() != null));
    }

    @Test
    void combinesBothSlotsOfTheSameMaterialBeforeGeneratingTheList() {
        var type = price.getType();
        when(extra.getType()).thenReturn(type);
        choose(0);
        choose(1);
        close();
        assertTrue(message().children().stream().anyMatch(c -> ClickEvent.copyToClipboard("?20x =emerald").equals(c.clickEvent())));
    }

    @Test
    void copyOnlyOffersQuantitiesTheShoppingListCanReadInFull() {
        assertNull(RequestPlan.copyList(Map.of()));
        assertNull(RequestPlan.copyList(Map.of(Material.EMERALD, 0L)));
        assertNull(RequestPlan.copyList(Map.of(Material.BOOK, 1L, Material.EMERALD, 1_000_000_000L)));
        var entries = new java.util.LinkedHashMap<Material, Long>();
        for (var material : Material.values()) {
            entries.put(material, 999_999_999L);
            if (entries.size() == ShelfSearch.MAX_TERMS + 1) break;
        }
        assertNull(RequestPlan.copyList(entries));
        entries.pollLastEntry();
        var action = RequestPlan.copyList(entries).clickEvent();
        String clipboard = ((ClickEvent.Payload.Text) action.payload()).value();
        var terms = ShelfSearch.list(book, clipboard).terms();
        assertEquals(entries.size(), terms.size());
        assertTrue(terms.stream().allMatch(term -> term.requested() == 999_999_999));
    }

    @Test
    void longShoppingListsCanBePastedOnePageAtATimeOrCopiedAsAWhole() {
        var amounts = new java.util.LinkedHashMap<Material, Long>();
        for (var type : Material.values()) {
            if (!type.name().endsWith("_ARMOR_TRIM_SMITHING_TEMPLATE")) continue;
            amounts.put(type, 999_999_999L);
            if (amounts.size() == 12) break;
        }
        assertEquals(12, amounts.size());
        var button = RequestPlan.copyList(amounts, "Copy missing");
        String all = ((ClickEvent.Payload.Text) button.clickEvent().payload()).value();
        var pages = button.children().stream().filter(part -> part.clickEvent() != null).toList();
        assertTrue(pages.size() >= 3);
        var draft = mock(WritableBookContent.class);
        var contents = new ArrayList<Filtered<String>>();
        var plain = PlainTextComponentSerializer.plainText();
        for (int i = 0; i < pages.size(); i++) {
            var page = pages.get(i);
            assertEquals("[P" + (i + 1) + "]", plain.serialize(page));
            assertEquals(ClickEvent.Action.COPY_TO_CLIPBOARD, page.clickEvent().action());
            String slice = ((ClickEvent.Payload.Text) page.clickEvent().payload()).value();
            assertEquals(i + 1 < pages.size(), slice.endsWith("\n+page"));
            assertNotNull(page.hoverEvent());
            contents.add(Filtered.of(slice, null));
        }
        when(draft.pages()).thenReturn(contents);
        when(book.getType()).thenReturn(Material.WRITABLE_BOOK);
        components.when(() -> ItemComponents.draft(book)).thenReturn(draft);
        assertEquals(ShelfSearch.list(book, all).terms(), ShelfSearch.from(buyer, book).terms());
        var shortList = RequestPlan.copyList(Map.of(Material.STONE, 12L, Material.BOOK, 3L));
        assertTrue(shortList.children().isEmpty());
    }

    @Test
    void pricesComeOnlyFromTheSelectedRowsAndOnlyTheBuyerGetsThemAtClose() {
        choose(3);
        verify(buyer, never()).sendMessage(any(Component.class));
        when(price.getAmount()).thenReturn(60);
        when(offer.getUses()).thenReturn(12);
        when(offer.getIngredients()).thenReturn(List.of(cost));
        choose(6);
        close();
        close();
        assertEquals("Private quotes · At selection [Copy list]\n#4 · 9 × item.minecraft.emerald + 1 × item.minecraft.book"
                + " → 1 × item.minecraft.enchanted_book · 10 left"
                + "\n#7 · 60 × item.minecraft.emerald → 1 × item.minecraft.enchanted_book · Sold out", received());
        verify(trader).getRecipe(3);
        verify(trader).getRecipe(6);
        verify(trader, never()).getRecipes();
        verify(trader, never()).getInventory();
        verify(trader, never()).sendMessage(any(Component.class));
        verify(window, never()).getSelectedRecipe();
        verify(book, never()).getItemMeta();
        verify(book, never()).setItemMeta(any());
        verify(inventory, never()).getStorageContents();
        verify(result, never()).effectiveName();
        verify(price, never()).setAmount(anyInt());
    }

    @Test
    void latestFiveDistinctRowsKeepTheirOriginalSlotNumbersAndRevisitOrder() {
        for (int slot = 0; slot < 7; slot++) choose(slot);
        when(price.getAmount()).thenReturn(5);
        choose(3);
        close();
        var lines = received().lines().skip(1).toList();
        assertEquals(List.of("#3", "#5", "#6", "#7", "#4"), lines.stream().map(line -> line.substring(0, 2)).toList());
        assertTrue(lines.getLast().contains("5 × item.minecraft.emerald"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"book", "hidden-book", "other-buyer", "untracked", "invisible", "off", "slot",
            "negative", "custom", "disabled", "unsent", "dead"})
    void rejectsIneligibleSelectionsBeforeRequestingThePrice(String reason) {
        switch (reason) {
            case "book" -> when(book.getType()).thenReturn(Material.BOOK);
            case "hidden-book" -> components.when(() -> ItemComponents.hidesName(book)).thenReturn(true);
            case "other-buyer" -> when(trader.getTrader()).thenReturn(null);
            case "untracked" -> when(trader.isTrackedBy(buyer)).thenReturn(false);
            case "invisible" -> when(trader.isInvisible()).thenReturn(true);
            case "off" -> HologramGroup.ACTIVITY.setHidden(buyer, true);
            case "custom" -> {
                var shop = mock(Merchant.class);
                when(view.getMerchant()).thenReturn(shop);
                when(window.getMerchant()).thenReturn(shop);
            }
            case "unsent" -> when(buyer.isChunkSent(0L)).thenReturn(false);
            case "dead" -> when(buyer.isDead()).thenReturn(true);
        }
        if (reason.equals("disabled")) {
            new MobLabels(null, true, false).onTradeSelect(new TradeSelectEvent(view, 1));
        } else {
            choose(reason.equals("negative") ? -1 : reason.equals("slot") ? 8 : 1);
        }
        close();
        verify(trader, never()).getRecipe(anyInt());
        verify(trader, never()).getRecipes();
        verify(buyer, never()).sendMessage(any(Component.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"empty", "no-price", "first", "second", "result", "activity", "changed-tool", "leave",
            "disabled", "different-merchant", "no-longer-visible"})
    void noStaleOrConcealedNotesLeakIntoChat(String reason) {
        choose(0);
        switch (reason) {
            case "empty" -> when(offer.getIngredients()).thenReturn(List.of());
            case "no-price" -> when(offer.getAdjustedIngredient1()).thenReturn(null);
            case "first" -> components.when(() -> ItemComponents.hidesName(price)).thenReturn(true);
            case "second" -> components.when(() -> ItemComponents.hidesName(extra)).thenReturn(true);
            case "result" -> components.when(() -> ItemComponents.hidesName(result)).thenReturn(true);
            case "activity" -> HologramGroup.GLOBAL.setHidden(buyer, true);
            case "changed-tool" -> when(book.getType()).thenReturn(Material.BOOK);
            case "leave" -> labels.clear(buyer);
            case "disabled" -> labels.disable();
            case "different-merchant" -> when(trader.getUniqueId()).thenReturn(UUID.randomUUID());
            case "no-longer-visible" -> when(buyer.canSee(trader)).thenReturn(false);
        }
        if (List.of("empty", "no-price", "first", "second", "result").contains(reason)) choose(0);
        close();
        verify(buyer, never()).sendMessage(any(Component.class));
    }

    @ParameterizedTest
    @EnumSource(value = InventoryCloseEvent.Reason.class, names = "PLAYER", mode = EnumSource.Mode.EXCLUDE)
    void forcedCloseDropsTheNotes(InventoryCloseEvent.Reason reason) {
        choose(0);
        labels.onTradeClose(new InventoryCloseEvent(view, reason));
        close();
        verify(buyer, never()).sendMessage(any(Component.class));
    }
}
