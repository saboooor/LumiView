package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BrewNotesTest extends ItemComponentFixture {
    @ParameterizedTest
    @CsvSource({"POTION,water,''", "POTION,awkward,nether_wart", "SPLASH_POTION,water,gunpowder",
            "POTION,long_weakness,fermented_spider_eye redstone",
            "POTION,strong_harming,nether_wart spider_eye fermented_spider_eye glowstone_dust",
            "SPLASH_POTION,strong_slowness,nether_wart sugar fermented_spider_eye glowstone_dust gunpowder",
            "LINGERING_POTION,long_invisibility,nether_wart golden_carrot fermented_spider_eye redstone gunpowder dragon_breath",
            "POTION,infested,nether_wart stone", "LINGERING_POTION,luck,''"})
    void plansOneOrderedRouteFromWater(Material type, String base, String order) {
        var names = BrewNotes.steps(type, base).stream().map(ItemIds::id).toList();
        assertEquals(order, String.join(" ", names));
    }

    @Test
    void distinguishesFuelFromBrewingIngredientsAndCopiesBoth() {
        var steps = BrewNotes.steps(Material.POTION, "long_strength");
        var note = BrewNotes.note(Material.POTION, "long_strength", steps, 0);
        assertTrue(PlainTextComponentSerializer.plainText().serialize(note).contains("3 fuel charges"));
        var buttons = note.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList();
        assertEquals(List.of(ClickEvent.copyToClipboard(
                "Drink · long strength\n1-3 water bottles\n1. nether wart\n2. blaze powder\n3. redstone"),
                ClickEvent.copyToClipboard("?3x =glass_bottle\n?2x =blaze_powder\n?1x =nether_wart\n?1x =redstone")), buttons);
    }

    @ParameterizedTest
    @CsvSource({"1,1,1", "2,1,1", "3,1,1", "4,2,1", "18,6,1", "19,7,2", "64,22,4", "99,33,5"})
    void countsOnlyWholeRunsAndCombinesStrengthIngredientsWithFuel(int bottles, int runs, int fuel) {
        var steps = BrewNotes.steps(Material.POTION, "long_strength");
        var note = BrewNotes.note(Material.POTION, "long_strength", steps, bottles);
        var text = PlainTextComponentSerializer.plainText().serialize(note);
        assertTrue(text.contains(runs + (runs == 1 ? " batch · " : " batches · ") + runs * 3 + " fuel charges"));
        String amount = bottles + (bottles == 1 ? " water bottle" : " water bottles");
        String count = runs + (runs == 1 ? " batch" : " batches");
        var buttons = note.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList();
        assertEquals(List.of(ClickEvent.copyToClipboard("Drink · long strength\n" + amount + "\nFuel " + fuel
                + " blaze powder\n" + count + " of 1-3\n1. nether wart\n2. blaze powder\n3. redstone"),
                ClickEvent.copyToClipboard("?" + bottles + "x =glass_bottle\n?" + (runs + fuel) + "x =blaze_powder\n?"
                        + runs + "x =nether_wart\n?" + runs + "x =redstone")), buttons);
    }

    @Test
    void exactlyTwentyChargesNeedOnlyOnePowderEvenWithAPartialLastBatch() {
        var steps = BrewNotes.steps(Material.LINGERING_POTION, "invisibility");
        var note = BrewNotes.note(Material.LINGERING_POTION, "invisibility", steps, 10);
        var text = PlainTextComponentSerializer.plainText().serialize(note);
        assertTrue(text.contains("10 bottles · 4 batches · 20 fuel charges"));
        assertEquals(ClickEvent.copyToClipboard("?10x =glass_bottle\n?1x =blaze_powder\n?4x =nether_wart\n"
                + "?4x =golden_carrot\n?4x =fermented_spider_eye\n?4x =gunpowder\n?4x =dragon_breath"),
                note.children().getLast().clickEvent());
    }

    @Test
    void missingRecipesAndConcealedBasesNeverProduceANote() {
        var viewer = mock(Player.class);
        var server = mock(Server.class);
        when(viewer.getServer()).thenReturn(server);
        var sample = mock(ItemStack.class);
        var water = mock(ItemStack.class);
        var wart = mock(ItemStack.class);
        when(sample.getType()).thenReturn(Material.POTION);
        when(water.getType()).thenReturn(Material.POTION);
        when(wart.getType()).thenReturn(Material.NETHER_WART);
        components.when(() -> ItemComponents.brewBase(sample)).thenReturn(null, "awkward");
        components.when(ItemComponents::waterBottle).thenReturn(water);
        BrewNotes.show(viewer, sample);
        verifyNoInteractions(viewer, server);
        try (var stacks = mockStatic(ItemStack.class)) {
            stacks.when(() -> ItemStack.of(Material.NETHER_WART)).thenReturn(wart);
            BrewNotes.show(viewer, sample);
            verify(server).getRecipe(org.bukkit.NamespacedKey.minecraft("brewing/potion_water_nether_wart"));
            verify(viewer).sendActionBar(any(Component.class));
            verify(viewer, never()).sendMessage(any(Component.class));
        }
    }
}
