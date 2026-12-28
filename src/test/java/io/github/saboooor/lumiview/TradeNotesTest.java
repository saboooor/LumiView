package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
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

    private String received() {
        var response = ArgumentCaptor.forClass(Component.class);
        verify(buyer).sendMessage(response.capture());
        return PlainTextComponentSerializer.plainText().serialize(response.getValue());
    }

    @Test
    void translatedEnchantmentsKeepTheirLevelButLoseInteractiveStylesAndExtraContent() {
        var description = Component.translatable("enchantment.minecraft.efficiency")
                .clickEvent(ClickEvent.runCommand("/op someone")).hoverEvent(Component.text("PRIVATE"))
                .append(Component.text("\nother line"));
        assertEquals(Component.translatable("enchantment.minecraft.efficiency", NamedTextColor.LIGHT_PURPLE)
                        .appendSpace().append(Component.translatable("enchantment.level.4")),
                TradeNotes.effect(description, 4, 5));
        assertEquals(Component.translatable("enchantment.minecraft.mending", NamedTextColor.LIGHT_PURPLE),
                TradeNotes.effect(Component.translatable("enchantment.minecraft.mending"), 1, 1));
        assertEquals(Component.translatable("enchantment.minecraft.efficiency", NamedTextColor.LIGHT_PURPLE)
                        .appendSpace().append(Component.text(40)), TradeNotes.effect(description, 40, 5));
    }

    @Test
    void customEnchantmentsAreBoundedPlainCaptionsEvenWithInvalidTranslationKeys() {
        var description = Component.text("  Careful\n\t Cutting  ").clickEvent(ClickEvent.suggestCommand("/private"));
        assertEquals(Component.text("Careful Cutting", NamedTextColor.LIGHT_PURPLE), TradeNotes.effect(description, 1, 1));
        assertEquals(Component.text("enchantment. line", NamedTextColor.LIGHT_PURPLE),
                TradeNotes.effect(Component.translatable("enchantment.\nline"), 1, 1));
        assertEquals(Component.text("a".repeat(24) + "…", NamedTextColor.LIGHT_PURPLE),
                TradeNotes.effect(Component.text("a".repeat(100)), 1, 1));
        assertNull(TradeNotes.effect(Component.empty(), 1, 1));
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
        assertEquals("Private quotes · At selection\n#4 · 9 × item.minecraft.emerald + 1 × item.minecraft.book"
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
