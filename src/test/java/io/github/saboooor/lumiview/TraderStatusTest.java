package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Villager;
import org.bukkit.entity.WanderingTrader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TraderStatusTest {
    private final PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();

    @ParameterizedTest
    @CsvSource({"0,Needs Weakness first", "-2,Needs Weakness first", "-1,Weakness · ∞ · Use golden apple",
            "1,Weakness · 1s · Use golden apple", "1219,Weakness · 1m 1s · Use golden apple"})
    void aCureNeedsActiveWeaknessAndShowsTheTimeToUseTheApple(int ticks, String expected) {
        assertEquals(expected, plain.serialize(TraderStatus.readiness(ticks)));
    }

    @ParameterizedTest
    @CsvSource({"1,10", "2,70", "3,150", "4,250"})
    void usesCumulativeExperienceAndHandlesTheDelayBeforePromotion(int level, int threshold) {
        Component job = Component.text("Farmer");
        assertEquals("Farmer · Level " + level + "\nXP " + (threshold - 1) + "/" + threshold
                + "\nRestocks today · 2", plain.serialize(TraderStatus.career(job, level, threshold - 1, 2)));
        assertTrue(plain.serialize(TraderStatus.career(job, level, threshold + 5, 1)).contains("Level threshold reached"));
    }

    @Test
    void aMasterHasNoFurtherExperienceTarget() {
        assertEquals("Librarian · Master\nRestocks today · 0",
                plain.serialize(TraderStatus.career(Component.text("Librarian"), 5, 450, 0)));
    }

    @Test
    void childrenOnlyShowGrowthAndNeverCreateOffers() {
        var baby = mock(Villager.class);
        when(baby.getAge()).thenReturn(-1220);
        when(baby.getAgeLock()).thenReturn(false, true);
        assertEquals("Growing · 1m 1s", plain.serialize(MobLabels.status(baby)));
        assertEquals("Baby · Age locked", plain.serialize(MobLabels.status(baby)));
        verify(baby, never()).getProfession();
        verify(baby, never()).getRecipes();
        verify(baby, never()).getInventory();
    }

    @Test
    void showsTheDepartureTimerOnlyWhenItRunsAndNotesTradingPauses() {
        var wandering = mock(WanderingTrader.class);
        when(wandering.getDespawnDelay()).thenReturn(601, 601, 0, -1);
        when(wandering.isTrading()).thenReturn(false, true);
        Component title = Component.translatable("entity.minecraft.wandering_trader", NamedTextColor.AQUA).append(Component.newline());
        for (String state : new String[]{"Departure · 31s", "Departure · 31s · Paused", "No departure timer", "No departure timer"}) {
            assertEquals(title.append(Component.text(state, NamedTextColor.GOLD)), MobLabels.status(wandering));
        }
        verify(wandering, never()).getRecipes();
        verify(wandering, never()).getTrader();
        verify(wandering, never()).getInventory();
    }
}
