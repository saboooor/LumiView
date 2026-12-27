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
import org.mockito.MockedStatic;

class ComposterRefreshTest {
    private final Player player = mock(Player.class);
    private final World world = mock(World.class);
    private final Block block = mock(Block.class);
    private final UUID worldId = UUID.randomUUID();
    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
    private final BukkitScheduler scheduler = mock(BukkitScheduler.class);
    private final LumiViewPlugin plugin = mock(LumiViewPlugin.class);

    private Runnable schedule() {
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

    private Levelled visibleComposter(MockedStatic<Bukkit> bukkit, int level) {
        bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
        when(world.isChunkLoaded(-1, 2)).thenReturn(true);
        var data = mock(Levelled.class);
        when(block.getBlockData()).thenReturn(data);
        when(data.getMaximumLevel()).thenReturn(8);
        when(data.getLevel()).thenReturn(level);
        when(player.getWorld()).thenReturn(world);
        UUID id = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(id);
        when(player.getEyeLocation()).thenReturn(new Location(world, -1, 65, 32));
        when(player.isChunkSent(Chunk.getChunkKey(-1, 2))).thenReturn(true);
        when(world.getPlayersSeeingChunk(-1, 2)).thenReturn(List.of(player));
        bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
        return data;
    }

    @Test
    void lastLayerUpdatesWhenCompostMaturesAndIgnoresAnObsoleteCallback() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            Runnable click = schedule();
            var data = visibleComposter(bukkit, 7);
            when(sender.nextEntityId()).thenReturn(40, 41);
            click.run();
            click.run();
            var tasks = ArgumentCaptor.forClass(Runnable.class);
            verify(scheduler, times(2)).runTaskLater(same(plugin), tasks.capture(), eq(20L));
            clearInvocations(block, sender);
            when(data.getLevel()).thenReturn(8);
            tasks.getAllValues().getFirst().run();
            verifyNoInteractions(block, sender);
            var latest = tasks.getValue();
            when(world.isChunkLoaded(-1, 2)).thenReturn(false, true);
            latest.run();
            verifyNoInteractions(block, sender);
            latest.run();
            verify(sender).updateText(player, 41, ActivityLabels.composterText(8, 8));
            verify(sender, never()).nextEntityId();
        }
    }

    @Test
    void showsTheNewLevelAndClearsItWhenEmptied() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            Runnable task = schedule();
            var data = visibleComposter(bukkit, 8);
            when(sender.nextEntityId()).thenReturn(42);

            task.run();
            verify(sender).spawnText(same(player), eq(42), any(), any(), eq(ActivityLabels.composterText(8, 8)),
                    anyInt(), anyFloat(), anyFloat(), any());
            when(data.getLevel()).thenReturn(0);
            task.run();
            verify(sender).destroy(player, 42);
            verify(sender).nextEntityId();
            verify(scheduler, never()).runTaskLater(any(), any(Runnable.class), anyLong());
        }
    }
}
