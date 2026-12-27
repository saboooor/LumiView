package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Campfire;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CampfireLabelsTest {
    private final World world = mock(World.class);
    private final Location base = new Location(world, 5, 64, 3);
    private final Campfire fire = mock(Campfire.class);
    private final org.bukkit.block.data.type.Campfire data = mock(org.bukkit.block.data.type.Campfire.class);

    @BeforeEach
    void setUp() {
        when(fire.getBlockData()).thenReturn(data);
        when(data.isLit()).thenReturn(true);
        when(fire.getSize()).thenReturn(4);
    }

    private void cook(int slot, int elapsed, int total) {
        ItemStack item = mock(ItemStack.class);
        when(fire.getItem(slot)).thenReturn(item);
        when(fire.getCookTime(slot)).thenReturn(elapsed);
        when(fire.getCookTimeTotal(slot)).thenReturn(total);
    }

    private static Component label(int count, String time) {
        return Component.text(count + " cooking", NamedTextColor.GOLD)
                .append(Component.text(" · ", NamedTextColor.GRAY))
                .append(Component.text(time, NamedTextColor.WHITE));
    }

    @Test
    void countsActiveSlotsAndRoundsTheSoonestRecipeUp() {
        assertTrue(TileDisplayLabels.isSupported(fire));
        cook(0, 550, 600);
        cook(1, 599, 600);
        when(fire.isCookingDisabled(1)).thenReturn(true);
        cook(3, 79, 100);
        var snap = TileDisplayLabels.snapshot(fire, base);
        assertEquals(label(2, "Next in 2s"), snap.text());
        assertEquals(new Location(world, 5.5, 65.05, 3.5), snap.textLoc());
        assertEquals(Display.Billboard.CENTER, snap.billboard());
        assertNull(snap.item());
    }

    @Test
    void skipsInactiveSlotsAndHandlesUnusualRecipeTimes() {
        assertNull(TileDisplayLabels.snapshot(fire, base));
        cook(0, 100, 0);
        cook(2, 10, 11);
        when(fire.getItem(2).isEmpty()).thenReturn(true);
        assertNull(TileDisplayLabels.snapshot(fire, base));
        cook(3, -1, Integer.MAX_VALUE);
        assertEquals(label(1, "107374183s"), TileDisplayLabels.snapshot(fire, base).text());
        when(fire.getCookTime(3)).thenReturn(Integer.MAX_VALUE);
        assertEquals(label(1, "Ready"), TileDisplayLabels.snapshot(fire, base).text());
    }

    @Test
    void updatesTheSameDisplayUntilTheFireGoesOut() {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(70);
        var labels = new TileDisplayLabels(sender);
        Block block = mock(Block.class);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.getBlockAt(base)).thenReturn(block);
        when(block.getState()).thenReturn(fire);
        when(block.getState(false)).thenReturn(fire);
        Player viewer = mock(Player.class);
        UUID id = UUID.randomUUID();
        when(viewer.getUniqueId()).thenReturn(id);
        when(viewer.isChunkSent(0L)).thenReturn(true);
        when(viewer.getEyeLocation()).thenReturn(base.clone().add(0, 1, 2));
        when(world.getPlayers()).thenReturn(List.of(viewer));
        labels.track(base);
        cook(1, 100, 140);

        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(viewer);
            labels.refresh();
            labels.refresh();
            verify(sender).spawnText(same(viewer), eq(70), any(), any(), eq(label(1, "2s")),
                    anyInt(), anyFloat(), anyFloat(), eq(Display.Billboard.CENTER));
            when(fire.getCookTime(1)).thenReturn(139);
            labels.refresh();
            verify(sender).updateText(viewer, 70, label(1, "1s"));
            when(data.isLit()).thenReturn(false);
            labels.refresh();
            labels.disable();
            verify(sender).destroy(viewer, 70);
        }
    }
}
