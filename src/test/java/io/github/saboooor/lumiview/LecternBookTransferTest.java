package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import io.papermc.paper.event.player.PlayerInsertLecternBookEvent;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Lectern;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTakeLecternBookEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LecternBookTransferTest {
    private final World world = mock(World.class);
    private final Player reader = mock(Player.class);
    private final UUID id = UUID.randomUUID();
    private final Location base = new Location(world, -3, 64, 20);
    private final Block block = mock(Block.class);
    private final Lectern lectern = mock(Lectern.class);
    private final ItemStack book = mock(ItemStack.class);
    private final PlayerInsertLecternBookEvent insert = mock(PlayerInsertLecternBookEvent.class);
    private final PlayerTakeLecternBookEvent take = mock(PlayerTakeLecternBookEvent.class);
    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
    private final ActivityLabels labels = new ActivityLabels(null, sender);

    @BeforeEach
    void setup() {
        when(sender.nextEntityId()).thenReturn(10, 11);
        when(reader.getUniqueId()).thenReturn(id);
        when(reader.isOnline()).thenReturn(true);
        when(reader.getWorld()).thenReturn(world);
        when(reader.getLocation()).thenAnswer(call -> new Location(world, -1, 64, 20));
        when(reader.getHeight()).thenReturn(1.5);
        when(reader.isChunkSent(Chunk.getChunkKey(-1, 1))).thenReturn(true);
        when(world.isChunkLoaded(-1, 1)).thenReturn(true);
        when(world.getBlockAt(base)).thenReturn(block);
        when(block.getLocation()).thenReturn(base);
        when(block.getType()).thenReturn(Material.LECTERN);
        when(lectern.isPlaced()).thenReturn(true);
        when(lectern.getLocation()).thenReturn(base);
        when(book.getType()).thenReturn(Material.WRITTEN_BOOK);
        when(insert.getPlayer()).thenReturn(reader);
        when(insert.getBlock()).thenReturn(block);
        when(insert.getBook()).thenReturn(book);
        when(take.getPlayer()).thenReturn(reader);
        when(take.getLectern()).thenReturn(lectern);
        when(take.getBook()).thenReturn(book);
    }

    @Test
    void animatesBothDirectionsForTheReaderAloneAndExpiresBothDisplays() {
        Location top = base.clone().add(.5, 1.1, .5);
        Location hand = new Location(world, -1, 64.9, 20);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(reader);
            labels.onInsertBook(insert);
            when(book.getType()).thenReturn(Material.WRITABLE_BOOK);
            labels.onTakeBook(take);
            verify(sender).animateItem(same(reader), eq(10), any(), eq(hand), eq(top), same(book), eq(.26f), eq(6));
            verify(sender).animateItem(same(reader), eq(11), any(), eq(top), eq(hand), same(book), eq(.26f), eq(6));
            verify(sender, times(2)).nextEntityId();
            verify(insert, never()).getLectern();
            for (int i = 0; i < 4; i++) labels.refresh();
            verify(sender).destroy(reader, 10);
            verify(sender).destroy(reader, 11);
            verifyNoMoreInteractions(sender);
        }
    }

    @Test
    void avoidsReadingAnUnavailableOrReplacedLectern() {
        when(lectern.isPlaced()).thenReturn(false, true);
        labels.onTakeBook(take);
        when(world.isChunkLoaded(-1, 1)).thenReturn(false, true);
        labels.onTakeBook(take);
        when(reader.isChunkSent(anyLong())).thenReturn(false, true);
        labels.onTakeBook(take);
        verify(world, never()).getBlockAt(any(Location.class));
        when(block.getType()).thenReturn(Material.STONE);
        labels.onTakeBook(take);
        verify(take, never()).getBook();
        verifyNoInteractions(sender);
    }

    @Test
    void hidingAnimationsAvoidsReadingOrAnimatingTheBook() {
        HologramGroup.ANIMATIONS.setHidden(reader, true);
        try {
            labels.onInsertBook(insert);
            labels.onTakeBook(take);
        } finally {
            HologramGroup.ANIMATIONS.setHidden(reader, false);
        }
        verify(insert, never()).getBook();
        verify(take, never()).getBook();
        verifyNoInteractions(sender);
    }

    @Test
    void skipsRemoteOrHiddenReadersBeforeFetchingTheBook() {
        when(reader.getWorld()).thenReturn(mock(World.class), world);
        labels.onInsertBook(insert);
        when(reader.getLocation()).thenReturn(new Location(world, 40, 64, 20));
        labels.onTakeBook(take);
        when(reader.getLocation()).thenReturn(new Location(world, -1, 64, 20));
        HologramGroup.GLOBAL.setHidden(reader, true);
        try {
            labels.onInsertBook(insert);
        } finally {
            HologramGroup.GLOBAL.setHidden(reader, false);
        }
        verify(insert, never()).getBook();
        verify(take, never()).getBook();
        verifyNoInteractions(sender);
    }

    @Test
    void skipsMissingNonBookAndHiddenItems() {
        when(take.getBook()).thenReturn(null).thenReturn(book);
        labels.onTakeBook(take);
        when(book.getType()).thenReturn(Material.APPLE, Material.WRITTEN_BOOK);
        labels.onTakeBook(take);
        var meta = mock(ItemMeta.class);
        when(book.hasItemMeta()).thenReturn(true);
        when(book.getItemMeta()).thenReturn(meta);
        when(meta.isHideTooltip()).thenReturn(true);
        labels.onInsertBook(insert);
        verifyNoInteractions(sender);
    }

    @Test
    void animationSettingDisablesBothHandlers() {
        var plugin = mock(LumiViewPlugin.class);
        var config = new YamlConfiguration();
        config.set("inventory-animations", false);
        when(plugin.getConfig()).thenReturn(config);
        var disabled = new ActivityLabels(plugin, sender);
        disabled.onInsertBook(insert);
        disabled.onTakeBook(take);
        verifyNoInteractions(insert, take, sender);
    }
}
