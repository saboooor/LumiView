package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.world.MoonPhase;
import java.util.List;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MoonCalendarTest {
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final World world = mock(World.class);
    private final Player player = mock(Player.class);
    private final ItemStack book = mock(ItemStack.class), clock = mock(ItemStack.class);
    private final SneakInspections tools = new SneakInspections(List.of(new MoonCalendar(labels)));
    private final PlayerToggleSneakEvent press = new PlayerToggleSneakEvent(player, true);

    @BeforeEach
    void setup() {
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInMainHand()).thenReturn(book);
        when(inventory.getItemInOffHand()).thenReturn(clock);
        when(book.getType()).thenReturn(Material.BOOK);
        when(clock.getType()).thenReturn(Material.CLOCK);
        when(player.getEyeLocation()).thenReturn(new Location(world, 1, 65, 1));
        when(player.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.hasSkyLight()).thenReturn(true);
        when(world.getTime()).thenReturn(18000L);
        when(world.getMoonPhase()).thenReturn(MoonPhase.NEW_MOON);
        var point = new RayTraceResult(new Vector(1, 65, 4), mock(Block.class), BlockFace.NORTH);
        when(world.rayTraceBlocks(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false))).thenReturn(point);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3, 4, 5, 6, 7, 8, 15})
    void countsDaysUntilTheFollowingFullMoon(int day) {
        var clockFace = new ClockFace(0, MoonPhase.getPhase(day));
        String text = PlainTextComponentSerializer.plainText().serialize(MoonCalendar.reading(clockFace));
        int remaining = 8 - day % 8;
        assertTrue(text.endsWith("\nNext full moon · " + remaining + (remaining == 1 ? " day" : " days")));
        assertEquals(MoonPhase.FULL_MOON, MoonPhase.getPhase(day + remaining));
    }

    @Test
    void theClockAndBookStayInHandAndOnlyTheReaderSeesTheCalendar() {
        tools.onSneak(press);
        verify(labels).showPrivateText(eq(player), eq(Sightline.label(new Location(world, 1, 65, 4), BlockFace.NORTH)),
                eq(MoonCalendar.reading(new ClockFace(0, MoonPhase.NEW_MOON))), eq(80));
        verifyNoMoreInteractions(labels);
        verify(book, never()).setAmount(anyInt());
        verify(clock, never()).setAmount(anyInt());
        verify(world, never()).getFullTime();
    }

    @Test
    void wrongToolsOrASneakReleaseDoNotTraceTheWorld() {
        tools.onSneak(new PlayerToggleSneakEvent(player, false));
        when(book.getType()).thenReturn(Material.WRITABLE_BOOK, Material.WRITTEN_BOOK, Material.BOOK);
        when(clock.getType()).thenReturn(Material.COMPASS);
        for (int i = 0; i < 3; i++) tools.onSneak(press);
        verify(player, never()).getEyeLocation();
        verifyNoInteractions(labels);
    }

    @Test
    void noReadingWithoutAnAimedSurfaceAndACyclingSky() {
        when(player.isChunkSent(0L)).thenReturn(false, true);
        when(world.hasSkyLight()).thenReturn(false, true);
        when(world.isFixedTime()).thenReturn(true);
        for (int i = 0; i < 3; i++) tools.onSneak(press);
        verify(world).isFixedTime();
        verify(world, never()).getTime();
        verify(world, never()).getMoonPhase();
        verifyNoInteractions(labels);
    }
}
