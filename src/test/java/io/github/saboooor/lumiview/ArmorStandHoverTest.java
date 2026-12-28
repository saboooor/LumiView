package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ArmorStandHoverTest {
    private final World world = mock(World.class);
    private final Player player = mock(Player.class);
    private final ArmorStand stand = mock(ArmorStand.class);
    private final ItemStack gear = mock(ItemStack.class);
    private final ItemStack empty = mock(ItemStack.class);
    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
    private final HoverLabels labels = new HoverLabels(mock(LumiViewPlugin.class), null, sender);
    private final Location base = new Location(world, 1, 64, 4);

    @BeforeEach
    void setup() {
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.isSneaking()).thenReturn(true);
        when(player.canSee(stand)).thenReturn(true);
        when(stand.isTrackedBy(player)).thenReturn(true);
        when(stand.isVisible()).thenReturn(true);
        when(stand.isValid()).thenReturn(true);
        when(stand.getLocation()).thenAnswer(call -> base.clone());
        when(stand.getHeight()).thenReturn((double) 1.975f);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(player.isChunkSent(0L)).thenReturn(true);
        var air = mock(Block.class);
        when(air.isEmpty()).thenReturn(true);
        when(world.getBlockAt(any(Location.class))).thenReturn(air);
        when(world.rayTraceEntities(any(), any(), anyDouble(), eq(0.0), any())).thenAnswer(call -> {
            Predicate<Entity> filter = call.getArgument(4);
            Location eye = call.getArgument(0);
            return filter.test(stand) ? new RayTraceResult(new Vector(1, eye.getY(), 4), stand) : null;
        });
        when(stand.getItem(any())).thenReturn(empty);
        when(empty.isEmpty()).thenReturn(true);
        when(gear.clone()).thenReturn(gear);
        when(gear.isSimilar(gear)).thenReturn(true);
        when(gear.computeTooltipLines(any(), same(player))).thenReturn(List.of(Component.text("Gilded")));
        when(sender.nextEntityId()).thenReturn(28);
    }

    private void aim(double height) {
        when(player.getEyeLocation()).thenReturn(new Location(world, 1, base.getY() + height, 1));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(player));
            labels.refresh();
        }
    }

    @ParameterizedTest
    @CsvSource({"false,1,.25,FEET", "false,1,.75,LEGS", "false,1,1.25,CHEST", "false,1,1.8,HEAD",
            "true,.5,.3,FEET", "true,.5,.5,LEGS", "true,.5,.7,CHEST", "true,.5,.96,HEAD", "false,2,3.5,HEAD"})
    void readsTheAimedSlotOnNormalSmallAndScaledStands(boolean small, double scale, double hit, EquipmentSlot slot) {
        double height = 1.975f * scale;
        when(stand.isSmall()).thenReturn(small);
        when(stand.getHeight()).thenReturn(height);
        when(stand.getItem(slot)).thenReturn(gear);
        aim(hit);
        aim(hit);
        verify(gear).computeTooltipLines(any(), same(player));
        verify(sender).spawnText(same(player), eq(28), any(), eq(base.clone().add(0, height + .18, 0)),
                any(), anyInt(), anyFloat(), anyFloat(), any());
        when(player.isSneaking()).thenReturn(false);
        aim(hit);
        verify(sender).destroy(player, 28);
    }

    @Test
    void overlappingRegionsPreferOccupiedBootsAndChestThenLeggings() {
        when(stand.getItem(EquipmentSlot.FEET)).thenReturn(gear, empty);
        when(stand.getItem(EquipmentSlot.CHEST)).thenReturn(gear, empty);
        when(stand.getItem(EquipmentSlot.LEGS)).thenReturn(gear);
        aim(.48);
        aim(1.1);
        verify(stand, never()).getItem(EquipmentSlot.LEGS);
        aim(.48);
        aim(1.1);
        verify(stand, times(2)).getItem(EquipmentSlot.LEGS);
    }

    @Test
    void smallStandsPrioritizeTheChestInTheHelmetOverlapAndSkipEmptySlots() {
        when(stand.isSmall()).thenReturn(true);
        when(stand.getHeight()).thenReturn((double) .9875f);
        when(stand.getItem(EquipmentSlot.CHEST)).thenReturn(gear, empty);
        when(stand.getItem(EquipmentSlot.HEAD)).thenReturn(gear);
        aim(.85);
        verify(stand, never()).getItem(EquipmentSlot.HEAD);
        aim(.85);
        verify(stand).getItem(EquipmentSlot.HEAD);
    }

    @Test
    void aFreeSpotCanShowHeldGearOnlyWhenTheStandHasArms() {
        when(stand.getItem(EquipmentSlot.OFF_HAND)).thenReturn(gear);
        aim(1.25);
        verify(stand, never()).getItem(EquipmentSlot.HAND);
        verifyNoInteractions(sender);
        when(stand.hasArms()).thenReturn(true);
        aim(1.25);
        verify(gear).computeTooltipLines(any(), same(player));
        when(stand.getItem(EquipmentSlot.OFF_HAND)).thenReturn(empty);
        aim(1.25);
        verify(sender).destroy(player, 28);
    }

    @Test
    void invisibleMarkersUntrackedAndObstructedStandsNeverExposeEquipment() {
        when(stand.isMarker()).thenReturn(true, false);
        when(stand.isVisible()).thenReturn(false, true);
        when(stand.isTrackedBy(player)).thenReturn(false, true);
        when(player.canSee(stand)).thenReturn(false, true);
        for (int i = 0; i < 4; i++) aim(1.8);
        when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(1, 65.8, 2)));
        aim(1.8);
        verify(stand, never()).getItem(any());
        verifyNoInteractions(sender);
    }

    @Test
    void hiddenEquipmentClearsAPreviouslyVisibleLabel() {
        when(stand.getItem(EquipmentSlot.HEAD)).thenReturn(gear);
        aim(1.8);
        var hidden = mock(ItemStack.class);
        var meta = mock(ItemMeta.class);
        when(hidden.hasItemMeta()).thenReturn(true);
        when(hidden.getItemMeta()).thenReturn(meta);
        when(meta.isHideTooltip()).thenReturn(true);
        when(stand.getItem(EquipmentSlot.HEAD)).thenReturn(hidden);
        aim(1.8);
        verify(sender).destroy(player, 28);
        verify(hidden, never()).computeTooltipLines(any(), any());
    }
}
