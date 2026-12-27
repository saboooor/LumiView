package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlacedEntityLifecycleTest {
    @Test
    void waitsForEntityLoadAndOnlyCleansUpTaggedModels(@TempDir Path folder) {
        var plugin = mock(LumiViewPlugin.class);
        when(plugin.namespace()).thenReturn("lumiview");
        when(plugin.getDataFolder()).thenReturn(folder.toFile());
        var items = new PlacedItems(plugin);
        World world = mock(World.class);
        when(world.getUID()).thenReturn(UUID.randomUUID());
        Chunk ready = mock(Chunk.class), waiting = mock(Chunk.class);
        when(world.getLoadedChunks()).thenReturn(new Chunk[]{ready, waiting});
        when(ready.getWorld()).thenReturn(world);
        when(waiting.getWorld()).thenReturn(world);
        when(ready.isEntitiesLoaded()).thenReturn(true);
        Entity startup = entity(true), later = entity(true), unrelated = entity(false);
        when(waiting.getEntities()).thenReturn(new Entity[0]);
        when(ready.getEntities()).thenReturn(new Entity[]{startup, unrelated});

        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getWorlds).thenReturn(List.of(world));
            bukkit.when(Bukkit::getScheduler).thenReturn(mock(BukkitScheduler.class));
            items.enable();
            verify(startup).remove();
            verify(waiting, never()).getEntities();

            items.loadEntities(new EntitiesLoadEvent(waiting, List.of(later, unrelated)));
            verify(later).remove();
            verify(unrelated, never()).remove();
            verify(waiting, never()).getEntities();
        }
    }

    private Entity entity(boolean tagged) {
        var entity = mock(Entity.class);
        var data = mock(PersistentDataContainer.class);
        when(entity.getPersistentDataContainer()).thenReturn(data);
        when(data.has(NamespacedKey.fromString("lumiview:potion_model"), PersistentDataType.BYTE)).thenReturn(tagged);
        return entity;
    }
}
