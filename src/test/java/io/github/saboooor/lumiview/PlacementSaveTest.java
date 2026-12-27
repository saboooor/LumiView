package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.saboooor.lumiview.PlacedItems.Position;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlacementSaveTest {
    @TempDir Path folder;
    private final Logger logger = mock(Logger.class);
    private final Position position = new Position(UUID.randomUUID(), 2, 70, 4);
    private PlacedItems items;

    @BeforeEach
    void setUp() {
        LumiViewPlugin plugin = mock(LumiViewPlugin.class);
        when(plugin.namespace()).thenReturn("lumiview");
        when(plugin.getDataFolder()).thenReturn(folder.toFile());
        when(plugin.getLogger()).thenReturn(logger);
        items = new PlacedItems(plugin);
    }

    private PlacedStack book(float rotation) {
        ItemStack book = mock(ItemStack.class);
        when(book.getType()).thenReturn(Material.BOOK);
        when(book.getAmount()).thenReturn(1);
        when(book.clone()).thenReturn(book);
        return new PlacedStack(List.of(book), rotation);
    }

    @Test
    void failedSnapshotCannotReplaceTheOriginalItemInALaterSave() throws IOException {
        assertTrue(items.store(position, book(90)));
        Path file = folder.resolve("potions.yml");
        String original = Files.readString(file);
        PlacedStack invalid = mock(PlacedStack.class);
        when(invalid.books()).thenThrow(new IllegalStateException("unavailable item data"));

        assertFalse(items.store(position, invalid));
        verify(logger).severe(contains("unavailable item data"));
        assertEquals(original, Files.readString(file));
        assertTrue(items.store(new Position(UUID.randomUUID(), 3, 70, 4), book(180)));
        String saved = Files.readString(file);
        assertTrue(saved.contains(position.world().toString()));
        assertTrue(saved.contains("rotation: 90.0"));
        assertTrue(saved.contains("rotation: 180.0"));
    }

    @Test
    void failedWriteCannotRemoveAnItemFromTheNextSave() throws IOException {
        assertTrue(items.store(position, book(90)));
        Path file = folder.resolve("potions.yml");
        String original = Files.readString(file);
        Path obstruction = Files.createDirectory(folder.resolve("potions.yml.tmp"));

        assertFalse(items.store(position, null));
        verify(logger).severe(contains("Cannot save placed items"));
        assertEquals(original, Files.readString(file));
        Files.delete(obstruction);
        assertTrue(items.store(new Position(UUID.randomUUID(), 3, 70, 4), book(180)));
        assertTrue(Files.readString(file).contains(position.world().toString()));
    }
}
