package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Cat;
import org.bukkit.entity.Parrot;
import org.bukkit.entity.Wolf;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PetCareTest extends ItemComponentFixture {
    @ParameterizedTest
    @CsvSource({"12,40,16,2,6.0,14.0,2,true", "12,40,16,1,6.0,14.0,2,false",
            "8,10,3,1,4.0,5.0,1,true", "3,10,2,3,1.5,2.5,4,false",
            "8.6,10,1,1,4.3,4.8,2,false", "2.5,31.5,1,29,1.3,1.8,29,true",
            "1,40,4294967294,1,0.5,20.0,1,true"})
    void onePortionCapsAtTheEffectiveMaximumAndTheStackCoversOnlyWholePortions(
            double health, double maximum, long gain, int stack, String before, String after, int needed, boolean enough) {
        assertEquals(Component.text("One portion · " + before + " → " + after + " ♥ · " + needed + " to full",
                enough ? NamedTextColor.GREEN : NamedTextColor.YELLOW), PetCare.meal(health, maximum, gain, stack));
    }

    @Test
    void noHealingEstimateForInvalidHealthOrEmptyStacks() {
        for (double bad : new double[]{0, -1, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertNull(PetCare.meal(bad, 20, 2, 1));
            assertNull(PetCare.meal(10, bad, 2, 1));
        }
        assertNull(PetCare.meal(9, 20, 0, 1));
        assertNull(PetCare.meal(10, 20, 3, 0));
        assertEquals(Component.text("Already at full health", NamedTextColor.GREEN), PetCare.meal(20, 20, 2, 2));
    }

    @Test
    void onlyOwnersCanCheckTheirWolfOrCatAndNoOfflineOwnerIsResolved() {
        var viewer = UUID.randomUUID();
        var food = mock(ItemStack.class);
        for (var pet : List.of(mock(Cat.class), mock(Wolf.class), mock(Parrot.class))) {
            when(pet.isTamed()).thenReturn(false, true);
            when(pet.getOwnerUniqueId()).thenReturn(UUID.randomUUID(), null, viewer);
            assertNull(PetCare.preview(pet, viewer, food));
            assertNull(PetCare.preview(pet, viewer, food));
            assertNull(PetCare.preview(pet, viewer, food));
            verify(pet, never()).isBreedItem(food);
            verify(pet, never()).getOwner();
            verify(pet, never()).getHealth();
            verify(pet, never()).getAttribute(any());
            verify(pet, never()).setSitting(anyBoolean());
        }
        verifyNoInteractions(food);
    }

    @Test
    void skippedFoodsDoNotTriggerAHealthLookupOrChangeTheAnimal() {
        var viewer = UUID.randomUUID();
        var wolf = mock(Wolf.class);
        var food = mock(ItemStack.class);
        when(wolf.isTamed()).thenReturn(true);
        when(wolf.getOwnerUniqueId()).thenReturn(viewer);
        when(wolf.isBreedItem(food)).thenReturn(false, true);
        components.when(() -> ItemComponents.petNutrition(food)).thenReturn(-1);
        assertNull(PetCare.preview(wolf, viewer, food));
        assertNull(PetCare.preview(wolf, viewer, food));
        verify(wolf, never()).getHealth();
        verify(wolf, never()).getAttribute(any());
        verify(food, never()).setAmount(anyInt());
        verify(wolf, never()).setHealth(anyDouble());
    }
}
