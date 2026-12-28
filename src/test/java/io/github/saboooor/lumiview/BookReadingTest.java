package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import net.kyori.adventure.text.Component;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.ChiseledBookshelf;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ChiseledBookshelfInventory;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BookReadingTest {
    private final BookReading reader = new BookReading();
    private final Player player = mock(Player.class);
    private final World world = mock(World.class);
    private final Block block = mock(Block.class);
    private final ChiseledBookshelf shelf = mock(ChiseledBookshelf.class);
    private final ChiseledBookshelfInventory contents = mock(ChiseledBookshelfInventory.class);
    private final ItemStack book = mock(ItemStack.class);
    private final ItemStack copy = mock(ItemStack.class);
    private final ItemStack feather = mock(ItemStack.class);
    private final ItemStack offhand = mock(ItemStack.class);
    private final PlayerInteractEvent click = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, feather,
            block, BlockFace.NORTH, EquipmentSlot.HAND, new Vector(.5, .25, 0));

    @BeforeEach
    void setup() {
        when(player.isSneaking()).thenReturn(true);
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInMainHand()).thenReturn(feather);
        when(inventory.getItemInOffHand()).thenReturn(offhand);
        when(offhand.isEmpty()).thenReturn(true);
        when(feather.getType()).thenReturn(Material.FEATHER);
        when(player.getEyeLocation()).thenAnswer(call -> new Location(world, 3.5, 64.25, 1));
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(player.isChunkSent(0L)).thenReturn(true);
        when(world.rayTraceBlocks(any(), any(), eq(5.0), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(3.5, 64.25, 4), block, BlockFace.NORTH));
        when(block.getLocation()).thenAnswer(call -> new Location(world, 3, 64, 4));
        when(block.getType()).thenReturn(Material.CHISELED_BOOKSHELF);
        var data = mock(org.bukkit.block.data.type.ChiseledBookshelf.class);
        when(block.getBlockData()).thenReturn(data);
        when(data.getFacing()).thenReturn(BlockFace.NORTH);
        when(data.isSlotOccupied(4)).thenReturn(true);
        when(block.getState(false)).thenReturn(shelf);
        when(shelf.getSlot(new Vector(.5, .25, 0))).thenReturn(4);
        when(shelf.getInventory()).thenReturn(contents);
        when(contents.getItem(4)).thenReturn(book);
        when(book.getType()).thenReturn(Material.WRITTEN_BOOK);
        when(book.clone()).thenReturn(copy);
    }

    @Test
    void opensACopyWithoutChangingTheComparatorOrSpendingTheFeather() {
        reader.onRead(click);
        assertEquals(Event.Result.DENY, click.useInteractedBlock());
        assertEquals(Event.Result.DENY, click.useItemInHand());
        verify(player).openBook(copy);
        verify(contents).getItem(4);
        verifyNoMoreInteractions(contents);
        verify(shelf, never()).setLastInteractedSlot(anyInt());
        verify(feather, never()).setAmount(anyInt());
        verify(book, never()).setAmount(anyInt());
    }

    @ParameterizedTest
    @ValueSource(strings = {"block-denied", "item-denied", "ordinary", "other-hand", "other-item", "container"})
    void leavesOtherClicksAndProtectionDecisionsAlone(String kind) {
        switch (kind) {
            case "block-denied" -> click.setUseInteractedBlock(Event.Result.DENY);
            case "item-denied" -> click.setUseItemInHand(Event.Result.DENY);
            case "ordinary" -> when(player.isSneaking()).thenReturn(false);
            case "other-hand" -> when(offhand.isEmpty()).thenReturn(false);
            case "other-item" -> when(feather.getType()).thenReturn(Material.STICK);
            case "container" -> when(block.getType()).thenReturn(Material.CHEST);
        }
        var blockResult = click.useInteractedBlock();
        var itemResult = click.useItemInHand();
        reader.onRead(click);
        assertEquals(blockResult, click.useInteractedBlock());
        assertEquals(itemResult, click.useItemInHand());
        verifyNoInteractions(shelf, contents);
        verify(player, never()).openBook(any(ItemStack.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"spectator", "unsent", "obstacle", "moved", "wrong-face"})
    void refusesUnverifiedClicksBeforeReadingAnyBook(String reason) {
        switch (reason) {
            case "spectator" -> when(player.getGameMode()).thenReturn(GameMode.SPECTATOR);
            case "unsent" -> when(player.isChunkSent(0L)).thenReturn(false);
            case "obstacle" -> when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean()))
                    .thenReturn(new RayTraceResult(new Vector(3.5, 64.25, 3), mock(Block.class), BlockFace.NORTH));
            case "moved" -> when(shelf.getSlot(any())).thenReturn(4, 5);
            case "wrong-face" -> when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean()))
                    .thenReturn(new RayTraceResult(new Vector(3.5, 64.25, 4), block, BlockFace.SOUTH));
        }
        reader.onRead(click);
        assertEquals(Event.Result.DENY, click.useInteractedBlock());
        verifyNoInteractions(contents);
        verify(player, never()).openBook(any(ItemStack.class));
    }

    @Test
    void hiddenAndUnsignedBooksStayOnTheShelfWithoutOpening() {
        when(book.getType()).thenReturn(Material.WRITABLE_BOOK, Material.WRITTEN_BOOK);
        var meta = mock(ItemMeta.class);
        when(book.hasItemMeta()).thenReturn(true);
        when(book.getItemMeta()).thenReturn(meta);
        when(meta.isHideTooltip()).thenReturn(true);
        reader.onRead(click);
        var again = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, feather,
                block, BlockFace.NORTH, EquipmentSlot.HAND, new Vector(.5, .25, 0));
        reader.onRead(again);
        assertEquals(Event.Result.DENY, click.useInteractedBlock());
        assertEquals(Event.Result.DENY, again.useInteractedBlock());
        verify(contents, times(2)).getItem(4);
        verifyNoMoreInteractions(contents);
        verify(player, never()).openBook(any(ItemStack.class));
    }

    @Test
    void missingWrittenContentDoesNotFallThroughToNormalRemoval() {
        doThrow(new IllegalArgumentException("missing content")).when(player).openBook(copy);
        reader.onRead(click);
        assertEquals(Event.Result.DENY, click.useInteractedBlock());
        verify(player).sendMessage(any(Component.class));
        verify(contents).getItem(4);
        verifyNoMoreInteractions(contents);
    }
}
