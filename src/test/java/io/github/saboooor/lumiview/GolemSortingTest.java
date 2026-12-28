package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.CopperGolem;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class GolemSortingTest extends ItemComponentFixture {
    private final GolemSorting tool = new GolemSorting();
    private final Player viewer = mock(Player.class);
    private final World world = mock(World.class);
    private final ItemStack ingot = mock(ItemStack.class);
    private final ItemStack sample = mock(ItemStack.class);
    private final ItemStack load = mock(ItemStack.class);
    private final CopperGolem golem = mock(CopperGolem.class);
    private final EntityEquipment gear = mock(EntityEquipment.class);
    private final PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();

    @BeforeEach
    void setup() {
        var inventory = mock(PlayerInventory.class);
        when(viewer.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(sample);
        when(viewer.getWorld()).thenReturn(world);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, 1, 65, 1));
        when(viewer.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(ingot.getType()).thenReturn(Material.COPPER_INGOT);
        when(golem.getEquipment()).thenReturn(gear);
        when(gear.getItemInMainHand()).thenReturn(load);
        when(golem.getGolemState()).thenReturn(CopperGolem.State.IDLE);
    }

    @ParameterizedTest
    @CsvSource({"IDLE,Empty hands", "GETTING_ITEM,Picking up", "GETTING_NO_ITEM,No pickup",
            "DROPPING_ITEM,Dropping off", "DROPPING_NO_ITEM,No drop-off"})
    void reportsEveryPublicJobWithoutInventingAnItem(CopperGolem.State state, String job) {
        when(golem.getGolemState()).thenReturn(state);
        when(load.isEmpty()).thenReturn(true);
        assertEquals(job, plain.serialize(GolemSorting.status(golem, sample)));
        verifyNoInteractions(sample);
    }

    @Test
    void matchingAVisibleLoadUsesTheMaterialRegardlessOfMetadata() {
        var type = mock(Material.class);
        when(type.translationKey()).thenReturn("block.minecraft.stone");
        when(load.getType()).thenReturn(type);
        when(load.getAmount()).thenReturn(8);
        when(sample.getType()).thenReturn(type, Material.SAND);
        String start = "Carrying · 8 × block.minecraft.stone";
        assertEquals(start + " · Matching material", plain.serialize(GolemSorting.status(golem, sample)));
        assertEquals(start + " · Different material", plain.serialize(GolemSorting.status(golem, sample)));
        components.when(() -> ItemComponents.hidesName(sample)).thenReturn(true);
        assertEquals(start, plain.serialize(GolemSorting.status(golem, sample)));
        components.when(() -> ItemComponents.hidesName(load)).thenReturn(true);
        assertEquals("Carrying", plain.serialize(GolemSorting.status(golem, sample)));
        verify(load, never()).getItemMeta();
        verify(load, never()).isSimilar(any());
        verify(gear, never()).setItemInMainHand(any());
    }

    @Test
    void hidesTheGolemUntilVisibleAndTracked() {
        when(golem.isValid()).thenReturn(true);
        when(golem.isTrackedBy(viewer)).thenReturn(true);
        when(golem.getWorld()).thenReturn(world);
        when(golem.getLocation()).thenAnswer(c -> new Location(world, 1, 64, 4));
        when(viewer.canSee(golem)).thenReturn(false, true);
        when(load.isEmpty()).thenReturn(true);
        when(world.rayTrace(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any()))
                .thenAnswer(call -> {
                    Predicate<Entity> filter = call.getArgument(6);
                    return filter.test(golem) ? new RayTraceResult(new Vector(1, 65, 4), golem) : null;
                });
        tool.inspect(viewer, ingot);
        verify(golem, never()).getEquipment();
        tool.inspect(viewer, ingot);
        verify(viewer).sendActionBar(Component.text("Empty hands", NamedTextColor.AQUA));
        verify(viewer, times(2)).getEyeLocation();
    }

    @Test
    void identifiesChestRolesWithoutReadingInventories() {
        var block = mock(Block.class);
        when(block.getType()).thenReturn(Material.BARREL, Material.CHEST, Material.TRAPPED_CHEST, Material.WAXED_COPPER_CHEST);
        components.when(() -> ItemComponents.copperChest(Material.WAXED_COPPER_CHEST)).thenReturn(true);
        when(world.rayTrace(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any()))
                .thenReturn(new RayTraceResult(new Vector(1, 65, 4), block, BlockFace.NORTH));
        for (int i = 0; i < 4; i++) tool.inspect(viewer, ingot);
        verify(viewer, times(2)).sendActionBar(Component.text("Drop-off chest · Empty or matching material", NamedTextColor.AQUA));
        verify(viewer).sendActionBar(Component.text("Pickup chest · Up to 16 items per trip", NamedTextColor.GOLD));
        verify(block, never()).getState();
        verify(block, never()).getState(anyBoolean());
        verify(ingot, never()).setAmount(anyInt());
    }
}
