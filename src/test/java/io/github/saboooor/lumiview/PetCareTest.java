package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.entity.Cat;
import org.bukkit.entity.Nautilus;
import org.bukkit.entity.Parrot;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.ZombieNautilus;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PetCareTest extends ItemComponentFixture {
    @ParameterizedTest
    @CsvSource({"12,40,16,2,6.0,14.0,2,true", "12,40,16,1,6.0,14.0,2,false",
            "3,15,4,1,1.5,3.5,3,false", "3,15,12,1,1.5,7.5,1,true",
            "8,10,3,1,4.0,5.0,1,true", "3,10,2,3,1.5,2.5,4,false",
            "8.6,10,1,1,4.3,4.8,2,false", "2.5,31.5,1,29,1.3,1.8,29,true",
            "1,40,4294967294,1,0.5,20.0,1,true"})
    void onePortionCapsAtTheEffectiveMaximumAndTheStackCoversOnlyWholePortions(
            double health, double maximum, long gain, int stack, String before, String after, int needed, boolean enough) {
        assertEquals(Component.text("One portion · " + before + " → " + after + " ♥ · " + needed + " to full",
                enough ? NamedTextColor.GREEN : NamedTextColor.YELLOW), PetCare.meal(health, maximum, gain, stack));
    }

    @Test
    void fractionalHealthUsesTheSameCapAndRoundingAsEachServerHeal() {
        assertEquals(Component.text("Already at full health", NamedTextColor.GREEN), PetCare.meal(20.3f, 20.3, 1, 1));
        assertEquals(Component.text("One portion · 9.7 → 10.2 ♥ · 1 to full", NamedTextColor.GREEN),
                PetCare.meal(19.3f, 20.3, 1, 1));
        assertEquals(Component.text("One portion · 12.2 → 20.2 ♥ · 1 to full", NamedTextColor.GREEN),
                PetCare.meal(24.4f, 40.4, 16, 1));
        assertEquals(Component.text("One portion · 1.2 → 1.7 ♥ · 2 to full", NamedTextColor.GREEN),
                PetCare.meal(2.3f, 4.3, 1, 2));
    }

    @Test
    void noHealingEstimateForInvalidHealthOrEmptyStacks() {
        for (double bad : new double[]{0, -1, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertNull(PetCare.meal(bad, 20, 2, 1));
            assertNull(PetCare.meal(10, bad, 2, 1));
        }
        assertNull(PetCare.meal(9, Double.MAX_VALUE, 1, 1));
        assertNull(PetCare.meal(100_000_000, 200_000_000, 1, 1));
        assertNull(PetCare.meal(9, 20, 0, 1));
        assertNull(PetCare.meal(10, 20, 3, 0));
        assertEquals(Component.text("Already at full health", NamedTextColor.GREEN), PetCare.meal(20, 20, 2, 2));
    }

    @ParameterizedTest
    @CsvSource({"1,1 in 3 per try,1 in 10 per try", "2,≈56% in 2 tries,≈19% in 2 tries",
            "3,≈70% in 3 tries,≈27% in 3 tries", "10,≈98% in 10 tries,≈65% in 10 tries",
            "12,>99% in 12 tries,≈72% in 12 tries", "64,>99% in 64 tries,>99% in 64 tries"})
    void treatsEstimateAtLeastOneSuccessWithoutPromisingAGuarantee(int count, String ordinary, String seeds) {
        var sample = mock(ItemStack.class);
        var plain = PlainTextComponentSerializer.plainText();
        when(sample.getAmount()).thenReturn(count);
        components.when(() -> ItemComponents.catTreat(sample)).thenReturn(true);
        components.when(() -> ItemComponents.parrotTreat(sample)).thenReturn(true);
        components.when(() -> ItemComponents.nautilusTreat(sample)).thenReturn(true);
        var parrot = mock(Parrot.class);
        assertTrue(plain.serialize(PetCare.wild(parrot, sample)).endsWith(seeds));
        verify(parrot, never()).isBreedItem(any(ItemStack.class));
        when(sample.getType()).thenReturn(Material.BONE);
        assertTrue(plain.serialize(PetCare.wild(mock(Wolf.class), sample)).endsWith(ordinary));
        assertTrue(plain.serialize(PetCare.wild(mock(Cat.class), sample)).endsWith(ordinary));
        for (var sea : List.of(mock(Nautilus.class), mock(ZombieNautilus.class))) {
            assertNull(PetCare.wild(sea, sample));
            when(sea.isAdult()).thenReturn(true);
            assertTrue(plain.serialize(PetCare.wild(sea, sample)).endsWith(ordinary));
            verify(sea, never()).getHealth();
            verify(sea, never()).getOwnerUniqueId();
        }
        verify(sample, never()).setAmount(anyInt());
    }

    @Test
    void thePoisonWarningUsesTheServerTagWithoutInspectingAParrotsOwnerOrHealth() {
        var cookie = mock(ItemStack.class);
        var viewer = UUID.randomUUID();
        var parrot = mock(Parrot.class);
        components.when(() -> ItemComponents.parrotPoison(cookie)).thenReturn(true, true, false);
        var danger = Component.text("Poisonous to parrots · Do not feed", NamedTextColor.RED);
        assertEquals(danger, PetCare.offering(parrot, viewer, cookie));
        when(parrot.isTamed()).thenReturn(true);
        assertEquals(danger, PetCare.offering(parrot, viewer, cookie));
        assertNull(PetCare.offering(parrot, viewer, cookie));
        verify(parrot, never()).getOwnerUniqueId();
        verify(parrot, never()).getHealth();
        verify(cookie, never()).setAmount(anyInt());
    }

    @Test
    void onlyWildParrotsTryTamingBeforeCheckingForPoisonWhenBothTagsMatch() {
        var bird = mock(Parrot.class);
        when(bird.isTamed()).thenReturn(false, true);
        var item = mock(ItemStack.class);
        when(item.getAmount()).thenReturn(1);
        components.when(() -> ItemComponents.parrotTreat(item)).thenReturn(true);
        components.when(() -> ItemComponents.parrotPoison(item)).thenReturn(true);
        assertEquals(Component.text("Taming · 1 in 10 per try", NamedTextColor.AQUA),
                PetCare.offering(bird, UUID.randomUUID(), item));
        assertEquals(Component.text("Poisonous to parrots · Do not feed", NamedTextColor.RED),
                PetCare.offering(bird, UUID.randomUUID(), item));
    }

    @Test
    void rejectsOtherFoodsEmptyStacksAndConcealedBonesAndChecksAnger() {
        var sample = mock(ItemStack.class);
        var wolf = mock(Wolf.class);
        when(sample.getType()).thenReturn(Material.STICK);
        when(sample.getAmount()).thenReturn(3);
        assertNull(PetCare.wild(wolf, sample));
        assertNull(PetCare.wild(mock(Cat.class), sample));
        assertNull(PetCare.wild(mock(Parrot.class), sample));
        when(sample.getType()).thenReturn(Material.BONE);
        components.when(() -> ItemComponents.hidesName(sample)).thenReturn(true, false);
        assertNull(PetCare.wild(wolf, sample));
        verify(wolf, never()).isAngry();
        when(wolf.isAngry()).thenReturn(true, false);
        assertEquals(Component.text("Wolf · Wait until calm", NamedTextColor.YELLOW), PetCare.wild(wolf, sample));
        when(sample.getAmount()).thenReturn(0);
        assertNull(PetCare.wild(wolf, sample));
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
    void visibleDyesShowTheCurrentAndProposedCollarWithoutApplyingEither() {
        var viewer = UUID.randomUUID();
        var sample = mock(ItemStack.class);
        var plain = PlainTextComponentSerializer.plainText();
        for (var pet : List.of(mock(Wolf.class), mock(Cat.class))) {
            when(pet.isTamed()).thenReturn(true);
            when(pet.getOwnerUniqueId()).thenReturn(viewer);
            when(pet.getCollarColor()).thenReturn(DyeColor.RED);
            boolean wolf = pet instanceof Wolf;
            components.when(() -> ItemComponents.collarDye(sample, wolf)).thenReturn(true);
            components.when(() -> ItemComponents.dyeColor(sample)).thenReturn(DyeColor.LIGHT_BLUE, DyeColor.RED, null);
            assertNull(PetCare.preview(pet, UUID.randomUUID(), sample));
            verify(pet, never()).getCollarColor();
            var preview = PetCare.preview(pet, viewer, sample);
            assertEquals("Collar · ■ item.minecraft.red_dye → ■ item.minecraft.light_blue_dye", plain.serialize(preview));
            assertEquals(TextColor.color(DyeColor.RED.getColor().asRGB()), preview.children().getFirst().color());
            assertEquals(TextColor.color(DyeColor.LIGHT_BLUE.getColor().asRGB()), preview.children().getLast().color());
            assertEquals("Collar · ■ item.minecraft.red_dye · Already wearing", plain.serialize(PetCare.preview(pet, viewer, sample)));
            assertNull(PetCare.preview(pet, viewer, sample));
            verify(pet, times(2)).getCollarColor();
            verify(pet, never()).setCollarColor(any());
            verify(pet, never()).getHealth();
            verify(pet, never()).getAttribute(any());
        }
        verify(sample, never()).setAmount(anyInt());
    }

    @Test
    void catsCheckTheirCollarBeforeEatingAndRequireTheRightDyeTag() {
        var owner = UUID.randomUUID();
        var cat = mock(Cat.class);
        var item = mock(ItemStack.class);
        when(cat.isTamed()).thenReturn(true);
        when(cat.getOwnerUniqueId()).thenReturn(owner);
        when(cat.getCollarColor()).thenReturn(DyeColor.WHITE);
        when(cat.isBreedItem(item)).thenReturn(false, true);
        components.when(() -> ItemComponents.collarDye(item, false)).thenReturn(false, true);
        components.when(() -> ItemComponents.dyeColor(item)).thenReturn(DyeColor.PINK);
        assertNull(PetCare.preview(cat, owner, item));
        assertNotNull(PetCare.preview(cat, owner, item));
        components.verify(() -> ItemComponents.petNutrition(item), never());
        verify(cat, never()).getAttribute(any());
    }

    @Test
    void nautilusMealsRequireAnOwnedAdultAndVisibleAcceptedFood() {
        var viewer = UUID.randomUUID();
        for (var mount : List.of(mock(Nautilus.class), mock(ZombieNautilus.class))) {
            var food = mock(ItemStack.class);
            when(mount.isTamed()).thenReturn(false, true);
            when(mount.getOwnerUniqueId()).thenReturn(UUID.randomUUID(), viewer);
            when(mount.isAdult()).thenReturn(false, true);
            for (int i = 0; i < 3; i++) assertNull(PetCare.preview(mount, viewer, food));
            verifyNoInteractions(food);
            verify(mount, never()).isBreedItem(any(ItemStack.class));
            when(mount.isBreedItem(food)).thenReturn(false, true);
            assertNull(PetCare.preview(mount, viewer, food));
            components.verify(() -> ItemComponents.nautilusHealing(food), never());
            components.when(() -> ItemComponents.nautilusHealing(food)).thenReturn(-1L, 0L);
            assertNull(PetCare.preview(mount, viewer, food));
            assertNull(PetCare.preview(mount, viewer, food));
            components.verify(() -> ItemComponents.nautilusHealing(food), times(2));
            verify(mount, never()).getHealth();
            verify(mount, never()).getInventory();
            verify(food, never()).setAmount(anyInt());
        }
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
