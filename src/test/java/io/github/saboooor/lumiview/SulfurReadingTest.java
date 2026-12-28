package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.SulfurCube;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SulfurReadingTest extends ItemComponentFixture {
    private final SulfurCube cube = mock(SulfurCube.class);
    private final ItemStack inside = mock(ItemStack.class);
    private final ItemStack sample = mock(ItemStack.class);
    private final Material oak = mock(Material.class);

    @BeforeEach
    void setup() {
        when(cube.getFuseTicks()).thenReturn(-1);
        when(cube.isAdult()).thenReturn(true);
        when(cube.getEquipped()).thenReturn(inside);
        when(oak.translationKey()).thenReturn("block.minecraft.oak_planks");
        when(sample.getType()).thenReturn(oak);
        when(inside.getType()).thenReturn(Material.RED_WOOL);
        components.when(() -> ItemComponents.swallowable(oak)).thenReturn(true);
    }

    private String read() {
        return PlainTextComponentSerializer.plainText().serialize(SulfurReading.preview(cube, sample));
    }

    @Test
    void materialOnlySwapDoesNotOfferASecondCopyOfTheSameBlock() {
        when(inside.isEmpty()).thenReturn(true, false);
        assertEquals("Can swallow · block.minecraft.oak_planks", read());
        assertEquals("Would swap for · block.minecraft.oak_planks", read());
        when(inside.getType()).thenReturn(oak);
        assertEquals("Already inside · block.minecraft.oak_planks", read());
        components.when(() -> ItemComponents.swallowable(oak)).thenReturn(false);
        assertTrue(read().contains("Cannot swallow"));
        when(sample.isEmpty()).thenReturn(true);
        assertEquals("Swallowed · block.minecraft.oak_planks", read());
        when(inside.isEmpty()).thenReturn(true);
        assertEquals("Sulfur cube · Empty", read());
        verify(cube, never()).swallow(any());
        verify(cube, never()).setEquipped(any());
        verify(inside, never()).isSimilar(any());
        verify(sample, never()).setAmount(anyInt());
    }

    @Test
    void noComparisonForConcealedMaterials() {
        components.when(() -> ItemComponents.hidesName(inside)).thenReturn(true, false);
        components.when(() -> ItemComponents.hidesName(sample)).thenReturn(true);
        assertNull(SulfurReading.preview(cube, sample));
        assertNull(SulfurReading.preview(cube, sample));
        verify(inside, never()).getType();
        verify(sample, never()).getType();
    }

    @Test
    void bucketsCompareMaterialsWithoutUsingNamesOrInspectingAnUnrelatedOffhand() {
        components.when(() -> ItemComponents.sulfurBlock(inside)).thenReturn(oak);
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("Bucket · block.minecraft.oak_planks", plain.serialize(SulfurReading.buckets(inside, sample)));
        components.verify(() -> ItemComponents.sulfurBlock(sample), never());
        when(sample.getType()).thenReturn(Material.SULFUR_CUBE_BUCKET);
        components.when(() -> ItemComponents.sulfurBlock(sample)).thenReturn(oak, Material.AIR, Material.RED_WOOL);
        assertTrue(plain.serialize(SulfurReading.buckets(inside, sample)).startsWith("Same block"));
        assertTrue(plain.serialize(SulfurReading.buckets(inside, sample)).startsWith("Only main hand"));
        assertEquals("Main · Unclassified / Offhand · Unclassified", plain.serialize(SulfurReading.buckets(inside, sample)));
        verify(inside, never()).isSimilar(any());
    }

    @Test
    void hiddenBucketContentsAreNeverReportedAsEmpty() {
        when(sample.getType()).thenReturn(Material.SULFUR_CUBE_BUCKET);
        components.when(() -> ItemComponents.sulfurBlock(inside)).thenReturn(null, Material.AIR);
        components.when(() -> ItemComponents.sulfurBlock(sample)).thenReturn(null, Material.AIR);
        assertNull(SulfurReading.buckets(inside, sample));
        assertNull(SulfurReading.buckets(inside, sample));
        var text = PlainTextComponentSerializer.plainText().serialize(SulfurReading.buckets(inside, sample));
        assertEquals("Neither cube has a block", text);
    }

    @Test
    void ageAndActiveFuseTakePriorityOverEquipment() {
        when(cube.getFuseTicks()).thenReturn(0, -1);
        when(cube.isAdult()).thenReturn(false);
        assertTrue(read().contains("Fuse lit"));
        assertTrue(read().contains("Too young"));
        verify(cube, never()).getEquipped();
        verifyNoInteractions(sample);
    }
}
