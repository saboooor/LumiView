package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.nio.file.Files;
import java.nio.file.Path;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReadPlacedBookTest {
    @TempDir Path folder;
    private final YamlConfiguration config = new YamlConfiguration();
    private final Player reader = mock(Player.class);
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final Interaction hitbox = mock(Interaction.class);
    private final ItemStack empty = mock(ItemStack.class);
    private final ItemStack book = mock(ItemStack.class);
    private final ItemStack copy = mock(ItemStack.class);
    private final PlayerInteractEntityEvent main = new PlayerInteractEntityEvent(reader, hitbox, EquipmentSlot.HAND);
    private PlacedItems items;

    @BeforeEach
    void setup() {
        var plugin = mock(LumiViewPlugin.class);
        when(plugin.getDataFolder()).thenReturn(folder.toFile());
        when(plugin.namespace()).thenReturn("lumiview");
        when(plugin.getConfig()).thenReturn(config);
        items = spy(new PlacedItems(plugin));
        when(reader.isSneaking()).thenReturn(true);
        when(reader.getInventory()).thenReturn(inventory);
        when(reader.canSee(hitbox)).thenReturn(true);
        when(hitbox.isTrackedBy(reader)).thenReturn(true);
        when(empty.isEmpty()).thenReturn(true);
        when(inventory.getItemInOffHand()).thenReturn(empty);
        when(book.getType()).thenReturn(Material.WRITTEN_BOOK);
        when(book.clone()).thenReturn(copy);
        doReturn(new PlacedItems.HoverTarget(null, book, 3)).when(items).hoverTarget(hitbox);
    }

    @Test
    void optInOpensACopyOfTheTopBookWithoutTouchingStorage() {
        assertFalse(items.tryRead(main, empty));
        verify(items, never()).hoverTarget(any());
        config.set("read-placed-books", true);
        assertTrue(items.tryRead(main, empty));
        verify(reader).openBook(copy);
        verify(inventory, never()).addItem(any(ItemStack.class));
        verify(hitbox, never()).remove();
        assertFalse(Files.exists(folder.resolve("potions.yml")));
    }

    @Test
    void leavesNormalRetrievalOffhandPlacementAndUnsignedBooksAlone() {
        config.set("read-placed-books", true);
        when(reader.isSneaking()).thenReturn(false, true);
        assertFalse(items.tryRead(main, empty));
        assertFalse(items.tryRead(main, book));
        assertFalse(items.tryRead(new PlayerInteractEntityEvent(reader, hitbox, EquipmentSlot.OFF_HAND), empty));
        when(inventory.getItemInOffHand()).thenReturn(book, empty);
        assertFalse(items.tryRead(main, empty));
        when(book.getType()).thenReturn(Material.WRITABLE_BOOK);
        assertFalse(items.tryRead(main, empty));
        verify(items).hoverTarget(hitbox);
        verify(reader, never()).openBook(any(ItemStack.class));
    }

    @Test
    void staleAndHiddenTargetsNeverOpenOrFallThroughToPickup() {
        config.set("read-placed-books", true);
        when(hitbox.isTrackedBy(reader)).thenReturn(false, true);
        when(reader.canSee(hitbox)).thenReturn(false, true);
        doReturn(null).when(items).hoverTarget(hitbox);
        for (int i = 0; i < 3; i++) assertTrue(items.tryRead(main, empty));
        verify(items).hoverTarget(hitbox);
        verify(reader, never()).openBook(any(ItemStack.class));
    }

    @Test
    void aHiddenSignedBookCannotBeReadOrAccidentallyPickedUp() {
        config.set("read-placed-books", true);
        var meta = mock(org.bukkit.inventory.meta.ItemMeta.class);
        when(book.hasItemMeta()).thenReturn(true);
        when(book.getItemMeta()).thenReturn(meta);
        when(meta.isHideTooltip()).thenReturn(true);
        assertTrue(items.tryRead(main, empty));
        verify(reader, never()).openBook(any(ItemStack.class));
        verify(hitbox, never()).remove();
    }

    @Test
    void missingWrittenContentCannotRemoveTheBook() {
        config.set("read-placed-books", true);
        doThrow(new IllegalArgumentException("missing content")).when(reader).openBook(copy);
        assertTrue(items.tryRead(main, empty));
        verify(reader).sendMessage(any(Component.class));
        verify(hitbox, never()).remove();
    }
}
