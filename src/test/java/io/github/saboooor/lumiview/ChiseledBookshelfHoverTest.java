package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.ChiseledBookshelf;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ChiseledBookshelfInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ChiseledBookshelfHoverTest {
    private final World world = mock(World.class);
    private final Player viewer = mock(Player.class);
    private final Block block = mock(Block.class);
    private final ChiseledBookshelf shelf = mock(ChiseledBookshelf.class);
    private final org.bukkit.block.data.type.ChiseledBookshelf data =
            mock(org.bukkit.block.data.type.ChiseledBookshelf.class);
    private final ChiseledBookshelfInventory inventory = mock(ChiseledBookshelfInventory.class);
    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
    private final HoverLabels labels = new HoverLabels(mock(LumiViewPlugin.class), null, sender);
    private final Location base = new Location(world, -3, 68, -5);
    private final ItemStack book = mock(ItemStack.class);

    @BeforeEach
    void setUp() {
        when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
        when(viewer.isChunkSent(Chunk.getChunkKey(-1, -1))).thenReturn(true);
        when(viewer.isChunkSent(Chunk.getChunkKey(0, -1))).thenReturn(true); // Looking west from X = 0.
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        when(world.getBlockAt(any(Location.class))).thenReturn(mock(Block.class));
        when(block.getX()).thenReturn(-3);
        when(block.getZ()).thenReturn(-5);
        when(block.getLocation()).thenAnswer(call -> base.clone());
        when(block.getType()).thenReturn(Material.CHISELED_BOOKSHELF);
        when(block.getBlockData()).thenReturn(data);
        when(block.getState(false)).thenReturn(shelf);
        when(shelf.getInventory()).thenReturn(inventory);
        when(sender.nextEntityId()).thenReturn(25);
        when(book.computeTooltipLines(any(), same(viewer))).thenReturn(List.of(Component.text("Travel log")));
        when(book.clone()).thenReturn(book);
    }

    private void aim(BlockFace face, Vector local) {
        Vector point = base.toVector().add(local);
        Location eye = point.toLocation(world).add(face.getDirection().multiply(2));
        eye.setDirection(face.getDirection().multiply(-1));
        when(viewer.getEyeLocation()).thenReturn(eye);
        when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false)))
                .thenReturn(new RayTraceResult(point, block, face));
        when(data.getFacing()).thenReturn(face);
    }

    private void refresh() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(viewer));
            labels.refresh();
        }
    }

    @ParameterizedTest
    @CsvSource({"NORTH,0,.875,.75,0", "WEST,1,0,.75,.5", "EAST,2,1,.75,.125",
            "SOUTH,3,.125,.25,1", "NORTH,4,.5,.25,0", "WEST,5,0,.25,.875"})
    void readsOnlyTheSlotAtTheRelativeHitAndClearsOnRemoval(BlockFace face, int slot, double x, double y, double z) {
        Vector local = new Vector(x, y, z);
        aim(face, local);
        when(shelf.getSlot(local)).thenReturn(slot);
        when(data.isSlotOccupied(slot)).thenReturn(true, false);
        when(inventory.getItem(slot)).thenReturn(book);

        refresh();
        verify(shelf).getSlot(local);
        verify(inventory).getItem(slot);
        verify(sender).spawnText(same(viewer), eq(25), any(),
                argThat(loc -> Math.abs(loc.getY() - (68 + y + .18)) < .001
                        && loc.toVector().subtract(base.toVector()).subtract(new Vector(.5, 0, .5))
                                .dot(face.getDirection()) > .5),
                eq(Component.empty().append(Component.text("Travel log"))), anyInt(), anyFloat(), anyFloat(), any());
        refresh();
        verify(sender).destroy(viewer, 25);
        verifyNoMoreInteractions(inventory);
        verify(shelf, never()).setLastInteractedSlot(anyInt());
    }

    @Test
    void skipsSideHitsUnsentChunksAndMissingSlots() {
        aim(BlockFace.NORTH, new Vector(.5, .75, 0));
        when(data.getFacing()).thenReturn(BlockFace.EAST, BlockFace.NORTH);
        when(shelf.getSlot(any())).thenReturn(-1, 6);
        refresh();
        refresh();
        refresh();
        when(viewer.isChunkSent(Chunk.getChunkKey(-1, -1))).thenReturn(false);
        refresh();
        verify(shelf, times(2)).getSlot(any());
        verifyNoInteractions(inventory, sender);
    }

    @Test
    void aSteadyViewDoesNotCopyTheSameBookMetadataOnEachRefresh() {
        aim(BlockFace.NORTH, new Vector(.5, .25, 0));
        when(shelf.getSlot(any())).thenReturn(4);
        when(data.isSlotOccupied(4)).thenReturn(true);
        when(inventory.getItem(4)).thenReturn(book);
        when(book.isSimilar(book)).thenReturn(true);
        when(book.hasItemMeta()).thenReturn(true);
        when(book.getItemMeta()).thenReturn(mock(ItemMeta.class));
        for (int i = 0; i < 10; i++) refresh();
        verify(book).getItemMeta();
        verify(book).computeTooltipLines(any(), same(viewer));
    }

    @Test
    void suppressesHiddenOrMissingBooksEvenIfTheSlotIsMarkedOccupied() {
        aim(BlockFace.NORTH, new Vector(.5, .25, 0));
        when(shelf.getSlot(any())).thenReturn(4);
        when(data.isSlotOccupied(4)).thenReturn(true);
        when(inventory.getItem(4)).thenReturn(null, book);
        ItemMeta meta = mock(ItemMeta.class);
        when(book.hasItemMeta()).thenReturn(true);
        when(book.getItemMeta()).thenReturn(meta);
        when(meta.isHideTooltip()).thenReturn(true);
        refresh();
        refresh();
        verifyNoInteractions(sender);
    }
}
