package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.world.WeatheringCopperState;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Sign;
import org.bukkit.entity.CopperGolem;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class WaxInspectionTest {
    private final Player player = mock(Player.class);
    private final World world = mock(World.class);
    private final ItemStack held = mock(ItemStack.class);
    private final Block block = mock(Block.class);
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final SneakInspections tools = new SneakInspections(List.of(new WaxInspection(labels)));
    private final PlayerToggleSneakEvent sneak = new PlayerToggleSneakEvent(player, true);
    private final PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();

    @BeforeEach
    void setup() {
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInMainHand()).thenReturn(held);
        when(held.getType()).thenReturn(Material.HONEYCOMB);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getEyeLocation()).thenReturn(new Location(world, 4, 65, 2));
        when(player.getWorld()).thenReturn(world);
        when(player.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
    }

    @AfterEach
    void reset() {
        HologramGroup.clear();
    }

    @ParameterizedTest
    @CsvSource({"COPPER_BLOCK,Fresh · Unwaxed", "EXPOSED_LIGHTNING_ROD,Exposed · Unwaxed",
            "WAXED_WEATHERED_CUT_COPPER_STAIRS,Weathered · Waxed",
            "WAXED_OXIDIZED_COPPER_GOLEM_STATUE,Oxidized · Waxed", "WAXED_COPPER_CHEST,Fresh · Waxed"})
    void readsCopperIncludingStorageFromTheMaterialAlone(Material type, String expected) {
        when(block.getType()).thenReturn(type);
        assertEquals(expected, plain.serialize(WaxInspection.reading(block)));
        verify(block, never()).getState(anyBoolean());
        verify(block, never()).getState();
    }

    @Test
    void excludesNonWeatheringCopperAndInspectsSignsWithoutReadingTheirText() {
        for (Material type : List.of(Material.COPPER_ORE, Material.RAW_COPPER_BLOCK, Material.COPPER_TORCH, Material.STONE)) {
            assertNull(WaxInspection.copperBlock(type));
        }
        var sign = mock(Sign.class);
        when(block.getType()).thenReturn(Material.OAK_WALL_SIGN, Material.BAMBOO_HANGING_SIGN);
        when(block.getState(false)).thenReturn(sign);
        when(sign.isWaxed()).thenReturn(false, true);
        assertEquals("Unwaxed", plain.serialize(WaxInspection.reading(block)));
        assertEquals("Waxed", plain.serialize(WaxInspection.reading(block)));
        verify(sign, times(2)).isWaxed();
        verifyNoMoreInteractions(sign);
    }

    @Test
    void oneGestureReadsTheFirstSurfaceAndLeavesHoneycombAlone() {
        when(held.getType()).thenReturn(Material.HONEY_BOTTLE, Material.HONEYCOMB);
        when(block.getType()).thenReturn(Material.WAXED_COPPER_BULB);
        when(world.rayTrace(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any()))
                .thenReturn(new RayTraceResult(new Vector(4, 65, 5), block, BlockFace.NORTH));
        tools.onSneak(sneak);
        HologramGroup.ACTIVITY.setHidden(player, true);
        tools.onSneak(sneak);
        HologramGroup.ACTIVITY.setHidden(player, false);
        tools.onSneak(new PlayerToggleSneakEvent(player, false));
        verifyNoInteractions(labels);
        tools.onSneak(sneak);
        verify(labels).showInspection(player, new Location(world, 4, 65, 4.9),
                WaxInspection.copperBlock(Material.WAXED_COPPER_BULB));
        verify(world).rayTrace(any(), any(), anyDouble(), any(), anyBoolean(), anyDouble(), any());
        verify(held, never()).setAmount(anyInt());
        verify(block, never()).setType(any());
        assertFalse(sneak.isCancelled());
    }

    @Test
    void onlyTheWaxedGolemStateMeansWaxedAndHiddenGolemsStayPrivate() {
        var golem = mock(CopperGolem.class);
        when(golem.getWorld()).thenReturn(world);
        when(golem.getLocation()).thenAnswer(call -> new Location(world, 4, 64, 5));
        when(golem.getHeight()).thenReturn(1.1);
        when(golem.isValid()).thenReturn(true);
        when(golem.isTrackedBy(player)).thenReturn(true);
        when(player.canSee(golem)).thenReturn(true);
        when(golem.isInvisible()).thenReturn(true, false);
        when(golem.getWeatheringState()).thenReturn(WeatheringCopperState.EXPOSED);
        when(golem.getOxidizing()).thenReturn(CopperGolem.Oxidizing.unset(), CopperGolem.Oxidizing.atTime(90),
                CopperGolem.Oxidizing.waxed());
        when(world.rayTrace(any(), any(), eq(6.0), any(), eq(false), eq(0.0), any())).thenAnswer(call -> {
            Predicate<Entity> filter = call.getArgument(6);
            return filter.test(golem) ? new RayTraceResult(new Vector(4, 65, 5), golem) : null;
        });
        tools.onSneak(sneak);
        verifyNoInteractions(labels);
        verify(golem, never()).getWeatheringState();
        for (int i = 0; i < 3; i++) tools.onSneak(sneak);
        verify(labels, times(2)).showInspection(same(player), any(),
                argThat((Component text) -> plain.serialize(text).equals("Exposed · Unwaxed")));
        verify(labels).showInspection(same(player), any(),
                argThat((Component text) -> plain.serialize(text).equals("Exposed · Waxed")));
        verify(golem, never()).setOxidizing(any());
        verify(golem, never()).getEquipment();
    }
}
