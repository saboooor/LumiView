package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Nautilus;
import org.bukkit.entity.Wolf;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

class MountArmorTest extends ItemComponentFixture {
    private final UUID viewer = UUID.randomUUID();
    private final ItemStack sample = mock(ItemStack.class);
    private final Nautilus sea = mock(Nautilus.class);
    private final PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();

    @Test
    void onlyBodyArmorForTheseMountsIsATool() {
        for (var tool : List.of(Material.COPPER_NAUTILUS_ARMOR, Material.LEATHER_HORSE_ARMOR, Material.NETHERITE_HORSE_ARMOR)) {
            assertTrue(MountArmor.tool(tool));
        }
        for (var other : List.of(Material.DIAMOND_CHESTPLATE, Material.WOLF_ARMOR, Material.SADDLE, Material.AIR)) {
            assertFalse(MountArmor.tool(other));
        }
    }

    @Test
    void youngWildAndOtherPlayersMountsAreSkippedBeforeEquipmentChecks() {
        assertNull(MountArmor.preview(mock(Wolf.class), viewer, sample));
        assertNull(MountArmor.preview(sea, viewer, sample));
        verify(sea, never()).isTamed();
        when(sea.isAdult()).thenReturn(true);
        assertNull(MountArmor.preview(sea, viewer, sample));
        verify(sea, never()).getOwnerUniqueId();
        when(sea.isTamed()).thenReturn(true);
        when(sea.getOwnerUniqueId()).thenReturn(UUID.randomUUID()).thenReturn(null);
        assertNull(MountArmor.preview(sea, viewer, sample));
        assertNull(MountArmor.preview(sea, viewer, sample));
        verify(sea, never()).getInventory();
        verify(sea, never()).getEquipment();
        verifyNoInteractions(sample);
    }

    @Test
    void hiddenOrIncompatiblePiecesCannotBeMistakenForAnEmptySlot() {
        when(sea.isAdult()).thenReturn(true);
        when(sea.isTamed()).thenReturn(true);
        when(sea.getOwnerUniqueId()).thenReturn(viewer);
        when(sea.getType()).thenReturn(EntityType.NAUTILUS);
        assertNull(MountArmor.preview(sea, viewer, sample));
        verify(sea, never()).getEquipment();
        var netherite = new ArmorStats(19, 3, 10);
        components.when(() -> ItemComponents.mountArmor(sample, EntityType.NAUTILUS)).thenReturn(netherite);
        var gear = mock(EntityEquipment.class);
        var worn = mock(ItemStack.class);
        when(sea.getEquipment()).thenReturn(gear);
        when(gear.getItem(EquipmentSlot.BODY)).thenReturn(worn);
        assertNull(MountArmor.preview(sea, viewer, sample));
        when(worn.isEmpty()).thenReturn(true);
        var result = MountArmor.preview(sea, viewer, sample);
        assertEquals("Armor 0 → 19 · Toughness 0 → 3 · Knockback resistance 0% → 10%", plain.serialize(result));
        assertEquals(NamedTextColor.GREEN, result.color());
        verify(sea, never()).getAttribute(any());
        verify(sea, never()).getInventory();
    }

    @Test
    void showsLostBenefitsAndEqualValuesOnDowngradesAndSidegrades() {
        var strong = new ArmorStats(19, 3, 10);
        var plainArmor = new ArmorStats(7, 0, 0);
        var result = strong.compare(plainArmor);
        assertEquals("Armor 19 → 7 · Toughness 3 → 0 · Knockback resistance 10% → 0%", plain.serialize(result));
        assertEquals(NamedTextColor.RED, result.color());
        assertTrue(result.children().stream().allMatch(c -> c.color() == NamedTextColor.RED));
        assertEquals("Armor 7 → 7", plain.serialize(plainArmor.compare(plainArmor)));
        assertEquals(NamedTextColor.GRAY, plainArmor.compare(plainArmor).color());
    }
}
