package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

class ProjectileReadingTest extends ItemComponentFixture {
    private final Player player = mock(Player.class);
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final ItemStack held = mock(ItemStack.class);
    private final ItemStack paper = mock(ItemStack.class);
    private final SneakInspections tools = new SneakInspections(List.of(new ProjectileReading()));

    @BeforeEach
    void setup() {
        when(player.getInventory()).thenReturn(inventory);
        when(player.getUniqueId()).thenReturn(java.util.UUID.randomUUID());
        when(inventory.getItemInMainHand()).thenReturn(held);
        when(inventory.getItemInOffHand()).thenReturn(paper);
        when(paper.getType()).thenReturn(Material.PAPER);
        when(held.getType()).thenReturn(Material.TRIDENT);
    }

    private String read() {
        tools.onSneak(new PlayerToggleSneakEvent(player, true));
        var text = ArgumentCaptor.forClass(Component.class);
        verify(player).sendActionBar(text.capture());
        return PlainTextComponentSerializer.plainText().serialize(text.getValue());
    }

    @ParameterizedTest
    @CsvSource({"false,false,Need water or rain", "true,false,Spin ready", "false,true,Spin ready", "true,true,Spin ready"})
    void riptideChecksThePlayersLocalConditions(boolean water, boolean rain, String status) {
        components.when(() -> ItemComponents.trident(held)).thenReturn(new ProjectileReading.Trident(2, 3, 0));
        when(player.isInWater()).thenReturn(water);
        when(player.isInRain()).thenReturn(rain);
        assertEquals("Riptide 3 · " + status + " · 2 durability", read());
        if (water) verify(player, never()).isInRain();
        verify(player, never()).getWorld();
        verify(held, never()).setAmount(anyInt());
    }

    @ParameterizedTest
    @CsvSource({"0,0,Repair first", "1,0,Repair first", "1,20,Repair first", "10,21,Cooldown 2s", "10,1,Cooldown 1s"})
    void checkBreakageAndCustomCooldownBeforeTheWeather(int left, int ticks, String status) {
        components.when(() -> ItemComponents.trident(held)).thenReturn(new ProjectileReading.Trident(left, 2, 0));
        when(player.getCooldown(held)).thenReturn(ticks);
        assertEquals("Riptide 2 · " + status + " · " + left + " durability", read());
        verify(player, never()).isInWater();
        verify(player, never()).isInRain();
        verify(player, never()).getCooldown(Material.TRIDENT);
    }

    @Test
    void ordinaryThrowsRemindThePlayerToRetrieveTheTrident() {
        components.when(() -> ItemComponents.trident(held)).thenReturn(new ProjectileReading.Trident(250, 0, 0));
        assertEquals("Throw ready · No Loyalty · 250 durability", read());
        verify(player, never()).isInWater();
        verify(player, never()).isInRain();
    }

    @Test
    void unbreakableItemsCanCarryLoyaltyWithoutADurabilityCount() {
        components.when(() -> ItemComponents.trident(held)).thenReturn(new ProjectileReading.Trident(null, 0, 3));
        assertEquals("Throw ready · Loyalty 3 · Unbreakable", read());
    }

    @Test
    void requireBothToolsVisibleDetailsAndAnIdlePlayer() {
        var event = new PlayerToggleSneakEvent(player, true);
        when(player.hasActiveItem()).thenReturn(true, false);
        tools.onSneak(event);
        when(held.getType()).thenReturn(Material.STICK, Material.TRIDENT);
        tools.onSneak(event);
        when(paper.getType()).thenReturn(Material.BOOK, Material.PAPER);
        tools.onSneak(event);
        tools.onSneak(event);
        components.verify(() -> ItemComponents.trident(held));
        verify(player, never()).sendActionBar(any(Component.class));
        verify(player, never()).getCooldown(held);
    }
}
