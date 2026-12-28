package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PotionReadingTest extends ItemComponentFixture {
    @ParameterizedTest
    @CsvSource({"1,1,''", "20,2,''", "21,0.25,00:00", "3600,1,03:00", "3600,0.25,00:45",
            "900,0.5,00:22", "73220,1,01:01:01", "-1,0.25,∞"})
    void listedTimeHandlesBriefScaledLongAndInfiniteEffects(int ticks, float scale, String expected) {
        assertEquals(expected.isEmpty() ? Component.empty() : Component.text(" · " + expected, NamedTextColor.AQUA),
                PotionReading.duration(ticks, scale));
    }

    @Test
    void paperComparesOnlyVisiblePotionsInOrderWithPlacementEnabled() {
        var potion = bottle(Material.POTION);
        var glass = bottle(Material.GLASS_BOTTLE);
        var hidden = bottle(Material.LINGERING_POTION);
        var splash = bottle(Material.SPLASH_POTION);
        assertNull(PotionReading.list(List.of(hidden, glass)));
        components.verify(() -> ItemComponents.brew(glass), never());
        var water = new ItemComponents.Brew(List.of(), 1f);
        components.when(() -> ItemComponents.brew(potion)).thenReturn(water);
        components.when(() -> ItemComponents.brew(splash)).thenReturn(water);
        var expected = Component.text("Potion · Listed effects", NamedTextColor.GOLD);
        for (String form : List.of("Splash", "Drink")) {
            expected = expected.appendNewline().append(Component.text(form + " · ", NamedTextColor.AQUA))
                    .append(Component.translatable("effect.none", NamedTextColor.GRAY));
        }
        var display = new PlacedStack(List.of(splash, glass, hidden, potion));
        assertTrue(display.potions());
        assertFalse(new PlacedStack(List.of(glass)).potions());
        clearInvocations(potion);
        var player = mock(Player.class);
        var paper = mock(ItemStack.class);
        when(paper.getType()).thenReturn(Material.PAPER);
        var box = mock(Interaction.class);
        var placed = mock(PlacedItems.class);
        var labels = mock(ActivityLabels.class);
        var config = new YamlConfiguration();
        var point = new Location(null, 1, 64, 4);
        when(box.getLocation()).thenAnswer(call -> point.clone());
        when(player.getEyeLocation()).thenReturn(point);
        when(placed.displayAt(box)).thenReturn(display);
        var inspection = new DisplayInspection(placed, labels, config);
        try (var sight = mockStatic(Sightline.class)) {
            var hit = new RayTraceResult(point.toVector(), box);
            sight.when(() -> Sightline.trace(player, point, 6, Interaction.class)).thenReturn(hit);
            config.set("potion-readings", false);
            inspection.inspect(player, paper);
            verifyNoInteractions(labels);
            config.set("potion-readings", true);
            inspection.inspect(player, paper);
            verify(labels).showPrivateText(player, point.clone().add(0, 1, 0), expected, 100);
            verifyNoMoreInteractions(labels);
            verify(player, never()).getInventory();
            verify(box, never()).remove();
            verify(potion, never()).setAmount(anyInt());
        }
    }

    @Test
    void featherPreservesSlotNumbersAndSkipsHiddenArrowsWithoutCountingInventory() {
        var plain = bottle(Material.ARROW);
        var hidden = bottle(Material.TIPPED_ARROW);
        var spectral = bottle(Material.SPECTRAL_ARROW);
        var tipped = bottle(Material.TIPPED_ARROW);
        var empty = new ItemComponents.Brew(List.of(), 0.125f);
        components.when(() -> ItemComponents.brew(tipped)).thenReturn(empty);
        var display = new PlacedStack(List.of(plain, hidden, spectral, tipped));
        var player = mock(Player.class);
        var feather = bottle(Material.FEATHER);
        var box = mock(Interaction.class);
        var placed = mock(PlacedItems.class);
        var labels = mock(ActivityLabels.class);
        var config = new YamlConfiguration();
        var point = new Location(null, 1, 64, 4);
        when(box.getLocation()).thenAnswer(call -> point.clone());
        when(player.getEyeLocation()).thenReturn(point);
        when(placed.displayAt(box)).thenReturn(display);
        var inspection = new DisplayInspection(placed, labels, config);
        try (var sight = mockStatic(Sightline.class)) {
            var hit = new RayTraceResult(point.toVector(), box);
            sight.when(() -> Sightline.trace(player, point, 6, Interaction.class)).thenReturn(hit);
            config.set("potion-readings", false);
            inspection.inspect(player, feather);
            verifyNoInteractions(player, labels);
            config.set("potion-readings", true);
            inspection.inspect(player, feather);
            var text = org.mockito.ArgumentCaptor.forClass(Component.class);
            verify(labels).showPrivateText(eq(player), eq(point.clone().add(0, 1, 0)), text.capture(), eq(100));
            var line = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(text.getValue());
            assertEquals("Arrows · Listed effects\n1 · Plain arrow\n3 · effect.minecraft.glowing · 00:10\n4 · effect.none", line);
            verify(player, never()).getInventory();
            verify(box, never()).remove();
        }
    }

    private static ItemStack bottle(Material type) {
        var item = mock(ItemStack.class);
        when(item.getType()).thenReturn(type);
        when(item.getAmount()).thenReturn(1);
        when(item.clone()).thenReturn(item);
        return item;
    }
}
