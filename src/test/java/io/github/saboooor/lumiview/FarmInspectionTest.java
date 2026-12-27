package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.Hatchable;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.block.data.type.TurtleEgg;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FarmInspectionTest {
    private final World world = mock(World.class);
    private final Block plant = mock(Block.class);
    private final Block ground = mock(Block.class);
    private final Ageable crop = mock(Ageable.class);
    private final Farmland soil = mock(Farmland.class);
    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
    private final ActivityLabels labels = new ActivityLabels(null, sender);
    private final Player viewer = mock(Player.class);
    private final UUID id = UUID.randomUUID();
    private final PlayerInteractEvent click = mock(PlayerInteractEvent.class);
    private final ItemStack offhand = mock(ItemStack.class);

    @BeforeEach
    void setup() {
        when(plant.getType()).thenReturn(Material.WHEAT);
        when(plant.getWorld()).thenReturn(world);
        when(plant.getLocation()).thenAnswer(call -> new Location(world, -1, 65, 4));
        when(plant.getX()).thenReturn(-1);
        when(plant.getY()).thenReturn(65);
        when(plant.getZ()).thenReturn(4);
        when(plant.getBlockData()).thenReturn(crop);
        when(plant.getRelative(BlockFace.DOWN)).thenReturn(ground);
        when(crop.getAge()).thenReturn(4);
        when(crop.getMaximumAge()).thenReturn(7);
        when(ground.getType()).thenReturn(Material.FARMLAND);
        when(ground.getBlockData()).thenReturn(soil);
        when(soil.getMoisture()).thenReturn(5);
        when(soil.getMaximumMoisture()).thenReturn(7);
        when(viewer.getUniqueId()).thenReturn(id);
        when(viewer.isSneaking()).thenReturn(true);
        when(viewer.isChunkSent(Chunk.getChunkKey(-1, 0))).thenReturn(true);
        PlayerInventory inventory = mock(PlayerInventory.class);
        when(viewer.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(offhand);
        when(offhand.isEmpty()).thenReturn(true);
        when(click.getPlayer()).thenReturn(viewer);
        when(click.getHand()).thenReturn(EquipmentSlot.HAND);
        when(click.getAction()).thenReturn(Action.RIGHT_CLICK_BLOCK);
        when(click.getClickedBlock()).thenReturn(plant);
        when(sender.nextEntityId()).thenReturn(88, 89);
    }

    @Test
    void inspectingASnifferEggShowsItsCurrentStageOnlyToTheViewer() {
        var egg = mock(Hatchable.class);
        when(plant.getType()).thenReturn(Material.SNIFFER_EGG);
        when(plant.getBlockData()).thenReturn(egg);
        when(egg.getHatch()).thenReturn(1);
        when(egg.getMaximumHatch()).thenReturn(2);
        labels.onFarmInspect(click);
        verify(sender).spawnText(same(viewer), eq(88), any(), eq(new Location(world, -.5, 66.1, 4.5)),
                eq(Component.text("Sniffer egg", NamedTextColor.AQUA)
                        .append(Component.text(" · Hatch stage 2/3", NamedTextColor.GOLD))),
                anyInt(), anyFloat(), anyFloat(), any());
        verify(world, never()).getPlayers();
        verify(egg, never()).setHatch(anyInt());
        verify(click, never()).setCancelled(anyBoolean());
    }

    @ParameterizedTest
    @CsvSource({"1,0,1 turtle egg,1", "4,2,4 turtle eggs,3"})
    void reportsTheNumberOfTurtleEggsSeparatelyFromTheirHatchStage(int count, int hatch, String name, int stage) {
        var eggs = mock(TurtleEgg.class);
        when(plant.getType()).thenReturn(Material.TURTLE_EGG);
        when(plant.getBlockData()).thenReturn(eggs);
        when(eggs.getEggs()).thenReturn(count);
        when(eggs.getHatch()).thenReturn(hatch);
        when(eggs.getMaximumHatch()).thenReturn(2);
        assertEquals(Component.text(name, NamedTextColor.AQUA)
                .append(Component.text(" · Hatch stage " + stage + "/3", NamedTextColor.GOLD)),
                ActivityLabels.farmText(plant));
        verify(plant, never()).getRelative(any(BlockFace.class));
        verify(eggs, never()).setEggs(anyInt());
    }

    @Test
    void combinesGrowthAndMoistureAndFlagsDrySoil() {
        assertEquals(Component.text("Growth 4/7", NamedTextColor.GOLD)
                .append(Component.text(" · ", NamedTextColor.GRAY))
                .append(Component.text("Moisture 5/7", NamedTextColor.AQUA)), ActivityLabels.farmText(plant));
        when(soil.getMoisture()).thenReturn(0);
        assertEquals(Component.text("Moisture 0/7", NamedTextColor.RED), ActivityLabels.farmText(ground));
        when(ground.getBlockData()).thenReturn(null);
        assertEquals(Component.text("Growth 4/7", NamedTextColor.GOLD), ActivityLabels.farmText(plant));
    }

    @Test
    void usesTheSpecificCropMaximumAndSkipsUnrelatedAgeableBlocks() {
        when(crop.getAge()).thenReturn(3);
        when(crop.getMaximumAge()).thenReturn(3);
        when(plant.getType()).thenReturn(Material.NETHER_WART);
        assertEquals(Component.text("Fully grown", NamedTextColor.GREEN), ActivityLabels.farmText(plant));
        when(plant.getType()).thenReturn(Material.CACTUS);
        assertNull(ActivityLabels.farmText(plant));
        verify(plant, never()).getRelative(any(BlockFace.class));
    }

    @Test
    void keepsOnePrivateReadingAndCleansItUpAfterFortyTicks() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(viewer);
            labels.onFarmInspect(click);
            labels.onFarmInspect(click);
            verify(sender).destroy(viewer, 88);
            verify(sender).spawnText(same(viewer), eq(89), any(), eq(new Location(world, -.5, 66.1, 4.5)),
                    any(), anyInt(), anyFloat(), anyFloat(), any());
            verify(world, never()).getPlayers();
            verify(click, never()).setCancelled(anyBoolean());
            for (int i = 0; i < 19; i++) labels.refresh();
            verify(sender, never()).destroy(viewer, 89);
            labels.refresh();
            labels.disable();
            verify(sender).destroy(viewer, 89);
        }
    }

    @Test
    void filtersOrdinaryClicksHeldItemsHiddenPlayersAndUnsentChunksBeforeReadingCrops() {
        when(click.getHand()).thenReturn(EquipmentSlot.OFF_HAND, EquipmentSlot.HAND);
        when(click.hasItem()).thenReturn(true, false);
        when(viewer.isSneaking()).thenReturn(false, true);
        when(offhand.isEmpty()).thenReturn(false, true);
        when(viewer.isChunkSent(anyLong())).thenReturn(false, true);
        for (int i = 0; i < 5; i++) labels.onFarmInspect(click);
        HologramGroup.GLOBAL.setHidden(viewer, true);
        try {
            labels.onFarmInspect(click);
        } finally {
            HologramGroup.GLOBAL.setHidden(viewer, false);
        }
        verify(plant, never()).getBlockData();
        verifyNoInteractions(sender);
    }
}
