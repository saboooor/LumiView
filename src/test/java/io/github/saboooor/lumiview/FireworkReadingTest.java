package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.datacomponent.item.Fireworks;
import java.util.Collections;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.RayTraceResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class FireworkReadingTest extends ItemComponentFixture {
    private final ItemStack held = mock(ItemStack.class);
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final Fireworks rocket = mock(Fireworks.class);
    private final PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();

    @BeforeEach
    void setup() {
        when(held.getType()).thenReturn(Material.FIREWORK_ROCKET);
        components.when(() -> ItemComponents.rocket(held)).thenReturn(rocket);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{held});
        when(held.isSimilar(held)).thenReturn(true);
        when(held.getAmount()).thenReturn(6);
    }

    @ParameterizedTest
    @CsvSource({"0,0.55–1.10", "1,1.05–1.60", "2,1.55–2.10", "3,2.05–2.60", "255,128.05–128.60"})
    void plainRocketShowsRandomFuseRangeAndOnlyMatchingLooseStacks(int flight, String range) {
        ItemStack matching = mock(ItemStack.class);
        when(held.isSimilar(matching)).thenReturn(true);
        when(matching.getAmount()).thenReturn(12);
        when(rocket.flightDuration()).thenReturn(flight);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{held, null, matching, mock(ItemStack.class)});
        assertEquals("Flight " + flight + " · 18 matching\nFuse · " + range + "s\nNo explosive stars",
                plain.serialize(FireworkReading.reading(held, inventory)));
        verify(inventory, never()).getArmorContents();
    }

    @ParameterizedTest
    @CsvSource({"0,432,7m 11s base", "371,432,1m 0s base", "430,432,1s base",
            "431,432,Repair before flight", "432,432,Repair before flight", "3,1200,19m 56s base",
            "1,2147483647,35791394m 5s base"})
    void aGlideHasOneFewerUsablePointsThanTheDisplayedDurability(int damage, int maximum, String result) {
        when(held.getType()).thenReturn(Material.ELYTRA);
        components.when(() -> ItemComponents.gliderWear(held)).thenReturn(new ItemComponents.Wear(damage, maximum));
        String line = "Elytra · " + (maximum - damage) + "/" + maximum + " · " + result;
        assertEquals(line, plain.serialize(FireworkReading.reading(held, inventory)));
        verifyNoInteractions(inventory);
        verify(held, never()).setAmount(anyInt());
    }

    @Test
    void rocketChecksIncludeEquippedWingsWithoutObscuringTheExplosiveWarning() {
        var wings = mock(ItemStack.class);
        when(wings.getType()).thenReturn(Material.ELYTRA);
        when(inventory.getChestplate()).thenReturn(wings);
        components.when(() -> ItemComponents.gliderWear(wings)).thenReturn(new ItemComponents.Wear(431, 432));
        when(rocket.effects()).thenReturn(List.of(FireworkEffect.builder().withColor(Color.LIME).build()));
        String text = plain.serialize(FireworkReading.reading(held, inventory));
        assertTrue(text.contains("Elytra · 1/432 · Repair before flight\nExplosive · 1 star"));
        components.when(() -> ItemComponents.gliderWear(wings)).thenReturn(null);
        assertFalse(plain.serialize(FireworkReading.reading(held, inventory)).contains("Elytra"));
        when(wings.getType()).thenReturn(Material.DIAMOND_CHESTPLATE);
        assertFalse(plain.serialize(FireworkReading.reading(held, inventory)).contains("Elytra"));
        verify(inventory, never()).setChestplate(any());
        verify(wings, never()).setAmount(anyInt());
    }

    @Test
    void hiddenOrUnavailableWingsAloneGiveNoReading() {
        when(held.getType()).thenReturn(Material.ELYTRA);
        assertNull(FireworkReading.reading(held, inventory));
        verifyNoInteractions(inventory);
    }

    @ParameterizedTest
    @EnumSource(FireworkEffect.Type.class)
    void starShowsItsTranslatedShapeAndColorsInOrder(FireworkEffect.Type type) {
        when(held.getType()).thenReturn(Material.FIREWORK_STAR);
        var effect = FireworkEffect.builder().with(type).withTrail().withFlicker()
                .withColor(Color.RED, Color.BLUE).withFade(Color.LIME).build();
        components.when(() -> ItemComponents.star(held)).thenReturn(effect);
        Component result = FireworkReading.reading(held, inventory);
        assertEquals("Firework star\n" + type.translationKey() + " · Trail · Flicker ■■ → ■", plain.serialize(result));
        var design = result.children().getLast();
        assertEquals(List.of(Color.RED, Color.BLUE, Color.LIME).stream().map(c -> TextColor.color(c.asRGB())).toList(),
                design.children().stream().filter(c -> plain.serialize(c).equals("■")).map(Component::color).toList());
        verifyNoInteractions(inventory);
    }

    @Test
    void customStacksHaveABoundedWarningAndDesignList() {
        var effect = FireworkEffect.builder().withColor(Collections.nCopies(24, Color.BLUE))
                .withFade(Collections.nCopies(9, Color.RED)).build();
        when(rocket.effects()).thenReturn(Collections.nCopies(100, effect));
        String text = plain.serialize(FireworkReading.reading(held, inventory));
        assertTrue(text.contains("Explosive · 100 stars"));
        assertTrue(text.endsWith("+97 more"));
        assertEquals(3, text.lines().filter(s -> s.endsWith("■■■■■■■■+16 → ■■■■■■■■+1")).count());
    }

    @Test
    void privateReadingRequiresPaperAndVisibleDetailsAndLeavesBothHandsAlone() {
        Player player = mock(Player.class);
        when(player.getInventory()).thenReturn(inventory);
        ItemStack offhand = mock(ItemStack.class);
        when(inventory.getItemInOffHand()).thenReturn(offhand);
        when(offhand.getType()).thenReturn(Material.AIR, Material.PAPER);
        var labels = mock(ActivityLabels.class);
        var tool = new FireworkReading(labels);
        tool.inspect(player, held);
        verify(player, never()).getEyeLocation();
        Location eye = new Location(null, 0, 0, 0);
        when(player.getEyeLocation()).thenReturn(eye);
        try (var trace = mockStatic(Sightline.class)) {
            tool.inspect(player, held);
            var point = mock(RayTraceResult.class);
            trace.when(() -> Sightline.block(player, eye, 6)).thenReturn(point);
            trace.when(() -> Sightline.label(eye, point)).thenReturn(eye);
            components.when(() -> ItemComponents.rocket(held)).thenReturn(null, rocket);
            tool.inspect(player, held);
            verify(inventory, never()).getStorageContents();
            verifyNoInteractions(labels);
            when(rocket.effects()).thenReturn(List.of(FireworkEffect.builder().withColor(Color.BLUE).build()));
            tool.inspect(player, held);
            verify(labels).showPrivateText(eq(player), eq(eye),
                    argThat(c -> plain.serialize(c).contains("Explosive · 1 star\n")), eq(100));
            when(held.getType()).thenReturn(Material.FIREWORK_STAR);
            tool.inspect(player, held);
            when(held.getType()).thenReturn(Material.ELYTRA);
            components.when(() -> ItemComponents.gliderWear(held)).thenReturn(new ItemComponents.Wear(0, 432));
            tool.inspect(player, held);
            verify(labels).showPrivateText(eq(player), eq(eye),
                    argThat(c -> plain.serialize(c).equals("Elytra · 432/432 · 7m 11s base")), eq(100));
            verifyNoMoreInteractions(labels);
            verify(held, never()).setAmount(anyInt());
            verify(offhand, never()).setAmount(anyInt());
        }
    }
}
