package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.block.BrewingStand;
import org.bukkit.block.Furnace;
import org.junit.jupiter.api.Test;

class ProgressBarTest {
    @Test
    void reusesAllSixStepsAndClampsOutOfBoundsProgress() {
        Furnace furnace = mock(Furnace.class);
        BrewingStand stand = mock(BrewingStand.class);
        when(furnace.getCookTimeTotal()).thenReturn(100);
        when(stand.getRecipeBrewTime()).thenReturn(100);
        for (int filled = 0; filled <= 5; filled++) {
            int elapsed = Math.max(1, filled * 20);
            int remaining = Math.max(1, 100 - elapsed);
            when(furnace.getCookTime()).thenReturn((short) elapsed, (short) (elapsed + 1));
            when(stand.getBrewingTime()).thenReturn(remaining, remaining + 1);
            Component cooking = FurnaceLabels.progressBar(furnace);
            Component brewing = BrewingStandLabels.progressBar(stand);
            assertSame(cooking, FurnaceLabels.progressBar(furnace));
            assertSame(brewing, BrewingStandLabels.progressBar(stand));
            if (filled != 0) assertNotEquals(cooking, brewing);
        }
        when(furnace.getCookTime()).thenReturn((short) 120);
        assertEquals(Component.empty().append(Component.text("█████", NamedTextColor.GOLD)),
                FurnaceLabels.progressBar(furnace));
        when(stand.getBrewingTime()).thenReturn(120);
        assertEquals(Component.empty().append(Component.text("█████", NamedTextColor.DARK_GRAY)),
                BrewingStandLabels.progressBar(stand));
        when(furnace.getCookTimeTotal()).thenReturn(0);
        when(stand.getRecipeBrewTime()).thenReturn(0);
        assertNull(FurnaceLabels.progressBar(furnace));
        assertNull(BrewingStandLabels.progressBar(stand));
    }
}
