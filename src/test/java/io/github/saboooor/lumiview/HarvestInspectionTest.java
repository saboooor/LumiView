package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.entity.Shearable;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.DyeColor;
import org.bukkit.entity.Bogged;
import org.bukkit.entity.CopperGolem;
import org.bukkit.entity.MushroomCow;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.Snowman;
import org.bukkit.entity.SulfurCube;
import org.junit.jupiter.api.Test;

class HarvestInspectionTest {
    @Test
    void onlyReadySheepAdvertiseTheirWool() {
        var sheep = mock(Sheep.class);
        when(sheep.readyToBeSheared()).thenReturn(false, false, true);
        when(sheep.isAdult()).thenReturn(false, true);
        when(sheep.getColor()).thenReturn(DyeColor.CYAN);
        assertEquals(Component.text("Lamb · Too young to shear", NamedTextColor.GRAY), HarvestInspection.reading(sheep));
        assertEquals(Component.text("Sheep · Waiting for wool", NamedTextColor.GRAY), HarvestInspection.reading(sheep));
        assertEquals(Component.text("Ready to shear", NamedTextColor.GREEN).appendSpace().append(DyeSwatches.WOOL.of(DyeColor.CYAN)),
                HarvestInspection.reading(sheep));
        verify(sheep).getColor();
    }

    @Test
    void mooshroomsWarnBeforeConversionButBabiesDoNotReadStewEffects() {
        var cow = mock(MushroomCow.class);
        when(cow.readyToBeSheared()).thenReturn(false, true);
        assertEquals(Component.text("Mooshroom · Not ready to shear", NamedTextColor.GRAY), HarvestInspection.reading(cow));
        verify(cow, never()).hasEffectsForNextStew();
        assertEquals(Component.text("Mooshroom · Shearing turns it into a cow", NamedTextColor.GOLD), HarvestInspection.reading(cow));
    }

    @Test
    void otherMobsUseOnlyThePaperReadinessFlag() {
        check(Snowman.class, "Remove pumpkin", "No pumpkin");
        check(Bogged.class, "Mushrooms ready", "Already sheared");
        check(CopperGolem.class, "Shear antenna item", "Nothing to shear");
    }

    @Test
    void aPrimedOrYoungSulfurCubeSkipsTheEquippedBlockCheck() {
        var cube = mock(SulfurCube.class);
        when(cube.getFuseTicks()).thenReturn(10, 0, -1);
        when(cube.isAdult()).thenReturn(false, true);
        when(cube.readyToBeSheared()).thenReturn(true, false);
        for (int i = 0; i < 2; i++) {
            assertEquals(Component.text("Sulfur cube · Fuse lit", NamedTextColor.RED), HarvestInspection.reading(cube));
        }
        assertEquals(Component.text("Sulfur cube · Too young to shear", NamedTextColor.GRAY), HarvestInspection.reading(cube));
        verify(cube, never()).readyToBeSheared();
        assertEquals(Component.text("Sulfur cube · Shear out block", NamedTextColor.GREEN), HarvestInspection.reading(cube));
        assertEquals(Component.text("Sulfur cube · Nothing to shear", NamedTextColor.GRAY), HarvestInspection.reading(cube));
    }

    private static void check(Class<? extends Shearable> type, String action, String empty) {
        var target = mock(type);
        when(target.readyToBeSheared()).thenReturn(true, false);
        var plain = PlainTextComponentSerializer.plainText();
        assertTrue(plain.serialize(HarvestInspection.reading(target)).endsWith(action));
        assertTrue(plain.serialize(HarvestInspection.reading(target)).endsWith(empty));
        verify(target, times(2)).readyToBeSheared();
        verifyNoMoreInteractions(target);
    }
}
