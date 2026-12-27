package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ComposterRefreshTest {
    private final World world = mock(World.class);
    private final Block block = mock(Block.class);
    private final UUID worldId = UUID.randomUUID();
    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);

    private Runnable schedule() {
        var scheduler = mock(BukkitScheduler.class);
        var plugin = mock(LumiViewPlugin.class);
        when(plugin.getConfig()).thenReturn(new YamlConfiguration());
        var labels = new ActivityLabels(plugin, sender);
        var event = mock(PlayerInteractEvent.class);
        when(event.getAction()).thenReturn(Action.RIGHT_CLICK_BLOCK);
        when(event.getClickedBlock()).thenReturn(block);
        when(block.getLocation()).thenAnswer(call -> new Location(world, -1, 64, 32));
        when(block.getType()).thenReturn(Material.COMPOSTER);
        when(world.getUID()).thenReturn(worldId);
        when(Bukkit.getScheduler()).thenReturn(scheduler);
        labels.onComposterInteract(event);
        var task = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler).runTask(same(plugin), task.capture());
        return task.getValue();
    }

    @Test
    void skipsUnloadedWorldOrChunkBeforeReadingTheBlock() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            Runnable task = schedule();
            task.run();
            verify(world, never()).isChunkLoaded(anyInt(), anyInt());
            bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
            task.run();
            verify(world).isChunkLoaded(-1, 2);
            verify(block, never()).getBlockData();
            verifyNoInteractions(sender);
        }
    }

    @Test
    void ignoresReplacementEvenIfItAlsoHasALevel() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            Runnable task = schedule();
            bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
            when(world.isChunkLoaded(-1, 2)).thenReturn(true);
            when(block.getType()).thenReturn(Material.WATER_CAULDRON);
            task.run();
            verify(block, never()).getBlockData();
            verifyNoInteractions(sender);
        }
    }

    @Test
    void showsTheNewLevelAndClearsItWhenEmptied() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            Runnable task = schedule();
            bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
            when(world.isChunkLoaded(-1, 2)).thenReturn(true);
            var data = mock(Levelled.class);
            when(block.getBlockData()).thenReturn(data);
            when(data.getMaximumLevel()).thenReturn(8);
            when(data.getLevel()).thenReturn(8);
            var player = mock(Player.class);
            UUID id = UUID.randomUUID();
            when(player.getUniqueId()).thenReturn(id);
            when(player.getEyeLocation()).thenReturn(new Location(world, -1, 65, 32));
            when(player.isChunkSent(Chunk.getChunkKey(-1, 2))).thenReturn(true);
            when(world.getPlayers()).thenReturn(List.of(player));
            when(world.getPlayersSeeingChunk(-1, 2)).thenReturn(List.of(player));
            bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
            when(sender.nextEntityId()).thenReturn(42);

            task.run();
            verify(sender).spawnText(same(player), eq(42), any(), any(), eq(ActivityLabels.composterText(8, 8)),
                    anyInt(), anyFloat(), anyFloat(), any());
            when(data.getLevel()).thenReturn(0);
            task.run();
            verify(sender).destroy(player, 42);
            verify(sender).nextEntityId();
        }
    }
}
