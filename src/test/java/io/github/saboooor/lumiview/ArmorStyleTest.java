package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ArmorStyleTest extends ItemComponentFixture {
    private final Player player = mock(Player.class);
    private final World world = mock(World.class);
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final ArmorStand stand = mock(ArmorStand.class);
    private final BrushInspection tool = new BrushInspection(labels, false, false, true, false, false);
    private final ItemStack brush = mock(ItemStack.class);

    @ParameterizedTest
    @CsvSource({"DIAMOND_HELMET,true", "CHAINMAIL_CHESTPLATE,true", "LEATHER_LEGGINGS,true",
            "LEATHER_BOOTS,true", "LEATHER_HORSE_ARMOR,true", "WOLF_ARMOR,true", "TURTLE_HELMET,true",
            "ARMOR_STAND,false", "DIAMOND_SWORD,false", "PLAYER_HEAD,false", "SHIELD,false"})
    void limitsTheHeldGestureToArmor(Material type, boolean expected) {
        assertEquals(expected, ArmorStyle.supports(type));
    }

    private void aim() {
        when(brush.getType()).thenReturn(Material.BRUSH);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(player.isChunkSent(0L)).thenReturn(true);
        when(player.getEyeLocation()).thenReturn(new Location(world, 1, 65, 1));
    }

    private ItemStack piece(Material type, ArmorStyle style) {
        var item = mock(ItemStack.class);
        when(item.getType()).thenReturn(type);
        components.when(() -> ItemComponents.armorStyle(item)).thenReturn(style);
        return item;
    }

    @Test
    void listsOnlyDecoratedArmorInOrderOnAVisibleTrackedStand() {
        aim();
        when(stand.isValid()).thenReturn(true);
        when(stand.isVisible()).thenReturn(true);
        when(stand.getY()).thenReturn(64.0);
        when(stand.getHeight()).thenReturn(2.0);
        when(stand.isTrackedBy(player)).thenReturn(true);
        when(player.canSee(stand)).thenReturn(false, true);
        when(world.rayTrace(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any()))
                .thenAnswer(call -> {
                    Predicate<Entity> visible = call.getArgument(6);
                    return visible.test(stand) ? new RayTraceResult(new Vector(1, 65, 4), stand) : null;
                });
        var head = piece(Material.DIAMOND_HELMET, new ArmorStyle(Component.text("Rib"), Component.text("Gold"), null));
        var legs = piece(Material.LEATHER_LEGGINGS,
                new ArmorStyle(Component.text("Dune"), Component.text("Iron"), Color.fromRGB(0x0022ee)));
        var feet = piece(Material.LEATHER_BOOTS, new ArmorStyle(null, null, Color.fromRGB(0xffffff)));
        when(stand.getItem(EquipmentSlot.HEAD)).thenReturn(head);
        var chest = piece(Material.IRON_CHESTPLATE, null);
        when(stand.getItem(EquipmentSlot.CHEST)).thenReturn(chest);
        when(stand.getItem(EquipmentSlot.LEGS)).thenReturn(legs);
        when(stand.getItem(EquipmentSlot.FEET)).thenReturn(feet);
        tool.inspect(player, brush);
        verify(stand, never()).getItem(any());
        tool.inspect(player, brush);
        var text = org.mockito.ArgumentCaptor.forClass(Component.class);
        verify(labels).showPrivateText(same(player), eq(new Location(world, 1, 64.7, 3.8)), text.capture(), eq(100));
        assertEquals("Armor design\nHead · Rib · Gold\nLegs · Dune · Iron · ■ #0022EE\nFeet · ■ #FFFFFF",
                PlainTextComponentSerializer.plainText().serialize(text.getValue()));
        assertTrue(ArmorStyle.reading(legs).children().contains(Component.text("■ ", TextColor.color(0x0022ee))));
        verify(stand, never()).getItem(EquipmentSlot.HAND);
        verify(stand, never()).getItem(EquipmentSlot.OFF_HAND);
        verify(stand, never()).setItem(any(), any());
        verify(brush, never()).setAmount(anyInt());
        verify(head, never()).getItemMeta();
    }

    @Test
    void markersHiddenAndInvalidStandsNeverExposeTheirEquipment() {
        when(stand.isValid()).thenReturn(false, true);
        when(stand.isMarker()).thenReturn(true, false);
        for (int i = 0; i < 3; i++) assertNull(ArmorStyle.outfit(stand));
        verify(stand, never()).getItem(any());
    }

    @Test
    void armorInTheMainHandRequiresABrushAndAnEnabledReadingAtAVisibleSurface() {
        aim();
        var gear = piece(Material.LEATHER_CHESTPLATE, new ArmorStyle(null, null, Color.fromRGB(0x003344)));
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(brush);
        when(brush.getType()).thenReturn(Material.PAPER, Material.BRUSH);
        new BrushInspection(labels, true, true, false, false, false).inspect(player, gear);
        tool.inspect(player, gear);
        verify(player, never()).getEyeLocation();
        var hit = new RayTraceResult(new Vector(1, 65, 3), mock(org.bukkit.block.Block.class), org.bukkit.block.BlockFace.NORTH);
        when(world.rayTraceBlocks(any(), any(), eq(6.0), any(), eq(false))).thenReturn(null, hit);
        tool.inspect(player, gear);
        verifyNoInteractions(labels);
        tool.inspect(player, gear);
        verify(labels).showPrivateText(player, new Location(world, 1, 65, 2.9), ArmorStyle.reading(gear), 100);
        verify(gear, never()).setItemMeta(any());
        verify(brush, never()).setAmount(anyInt());
    }
}
