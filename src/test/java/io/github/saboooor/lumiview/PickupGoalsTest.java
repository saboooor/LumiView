package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.destroystokyo.paper.ClientOption;
import io.papermc.paper.datacomponent.item.WritableBookContent;
import io.papermc.paper.text.Filtered;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

class PickupGoalsTest extends ItemComponentFixture {
    private final LumiViewPlugin plugin = mock(LumiViewPlugin.class);
    private final PickupGoals goals = new PickupGoals(plugin);
    private final BukkitScheduler scheduler = mock(BukkitScheduler.class);
    private final Player player = mock(Player.class);
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final WritableBookContent draft = mock(WritableBookContent.class);
    private final ItemStack book = stack(Material.WRITABLE_BOOK, 1);
    private final ItemStack stone = stack(Material.STONE, 57);
    private final ItemStack accepted = stack(Material.STONE, 7);
    private final Item drop = mock(Item.class);
    private final EntityPickupItemEvent event = new EntityPickupItemEvent(player, drop, 25);
    private MockedStatic<Bukkit> bukkit;

    private static ItemStack stack(Material type, int amount) {
        var stack = mock(ItemStack.class);
        when(stack.getType()).thenReturn(type);
        when(stack.getAmount()).thenReturn(amount);
        return stack;
    }

    @BeforeEach
    void setup() {
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.isOnline()).thenReturn(true);
        when(player.canSee(drop)).thenReturn(true);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(book);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{stone});
        when(drop.getItemStack()).thenReturn(accepted);
        components.when(() -> ItemComponents.draft(book)).thenReturn(draft);
        when(draft.pages()).thenReturn(List.of(Filtered.of("?64x =stone", "?96x =stone")));
    }

    @AfterEach
    void close() {
        bukkit.close();
        HologramGroup.clear();
    }

    private void nextTick() {
        var job = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler).runTask(same(plugin), job.capture());
        clearInvocations(scheduler);
        job.getValue().run();
    }

    @Test
    void aPartialPickupOnlyConfirmsAfterStorageChangesAndCanRearm() throws ReflectiveOperationException {
        var handler = PickupGoals.class.getMethod("onPickup", EntityPickupItemEvent.class).getAnnotation(EventHandler.class);
        assertTrue(handler.ignoreCancelled());
        assertEquals(EventPriority.MONITOR, handler.priority());
        doReturn(player.getUniqueId()).when(drop).getOwner();
        goals.onPickup(event);
        verify(player, never()).sendActionBar(any(Component.class));
        when(stone.getAmount()).thenReturn(64);
        nextTick();
        goals.onPickup(event);
        verifyNoInteractions(scheduler);
        when(stone.getAmount()).thenReturn(57);
        goals.onPickup(event);
        when(stone.getAmount()).thenReturn(66);
        nextTick();
        verify(player).sendActionBar(Component.text("Goal met · stone 64/64", NamedTextColor.GREEN));
        verify(player).sendActionBar(Component.text("Goal met · stone 66/64", NamedTextColor.GREEN));
        verify(player, never()).sendMessage(any(Component.class));
        verify(inventory, never()).getItemInMainHand();
        assertFalse(event.isCancelled());
        assertEquals(25, event.getRemaining());
    }

    @Test
    void simultaneousGoalsShareOneConfirmationWithoutDoubleCounting() {
        when(draft.pages()).thenReturn(List.of(Filtered.of("?64x =stone\n?4x =oak_log\n?1x =writable_book", null)));
        var logs = stack(Material.OAK_LOG, 5);
        var spare = stack(Material.WRITABLE_BOOK, 1);
        goals.onPickup(event);
        goals.onPickup(event);
        when(drop.getItemStack()).thenReturn(logs, spare);
        goals.onPickup(event);
        goals.onPickup(event);
        when(stone.getAmount()).thenReturn(64);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{stone, spare, logs});
        nextTick();
        verify(player).sendActionBar(Component.text("Goal met · stone 64/64 · oak_log 5/4 · +1", NamedTextColor.GREEN));
    }

    @ParameterizedTest
    @ValueSource(strings = {"notAdded", "hidden", "filtered", "changed", "bookHidden", "drops", "activity", "offline", "dead"})
    void rechecksStorageTheReadableListAndPreferencesOnTheNextTick(String change) {
        goals.onPickup(event);
        if (!change.equals("notAdded")) when(stone.getAmount()).thenReturn(64);
        switch (change) {
            case "hidden" -> components.when(() -> ItemComponents.hidesName(stone)).thenReturn(true);
            case "filtered" -> when(player.getClientOption(ClientOption.TEXT_FILTERING_ENABLED)).thenReturn(true);
            case "changed" -> when(draft.pages()).thenReturn(List.of(Filtered.of("?63x =stone", null)));
            case "bookHidden" -> components.when(() -> ItemComponents.hidesName(book)).thenReturn(true);
            case "drops" -> HologramGroup.DROPS.setHidden(player, true);
            case "activity" -> HologramGroup.ACTIVITY.setHidden(player, true);
            case "offline" -> when(player.isOnline()).thenReturn(false);
            case "dead" -> when(player.isDead()).thenReturn(true);
        }
        nextTick();
        verify(player, never()).sendActionBar(any(Component.class));
    }

    @Test
    void noWorkForMobsOrdinaryPickupsOrShortfalls() {
        goals.onPickup(new EntityPickupItemEvent(mock(Zombie.class), drop, 0));
        verifyNoInteractions(inventory);
        var shield = stack(Material.SHIELD, 1);
        when(inventory.getItemInOffHand()).thenReturn(shield, book);
        goals.onPickup(event);
        verifyNoInteractions(drop, draft);
        when(accepted.getAmount()).thenReturn(6);
        goals.onPickup(event);
        when(accepted.getType()).thenReturn(Material.STONE_SLAB);
        goals.onPickup(event);
        verify(inventory).getStorageContents();
        verifyNoInteractions(scheduler);
    }

    @ParameterizedTest
    @ValueSource(strings = {"owner", "vanished", "invisible", "hidden", "spectator", "disabled", "filtered"})
    void suppressedDropsAndWrongQuantitiesDoNotQueueAConfirmation(String reason) {
        switch (reason) {
            case "owner" -> when(drop.getOwner()).thenReturn(UUID.randomUUID());
            case "vanished" -> when(player.canSee(drop)).thenReturn(false);
            case "invisible" -> when(drop.isInvisible()).thenReturn(true);
            case "hidden" -> components.when(() -> ItemComponents.hidesName(accepted)).thenReturn(true);
            case "spectator" -> when(player.getGameMode()).thenReturn(GameMode.SPECTATOR);
            case "disabled" -> HologramGroup.GLOBAL.setHidden(player, true);
            case "filtered" -> when(player.getClientOption(ClientOption.TEXT_FILTERING_ENABLED)).thenReturn(true);
        }
        goals.onPickup(event);
        verifyNoInteractions(scheduler);
    }
}
