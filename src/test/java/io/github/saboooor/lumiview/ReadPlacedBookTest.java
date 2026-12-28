package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ReadPlacedBookTest extends ItemComponentFixture {
    @TempDir Path folder;
    private final YamlConfiguration config = new YamlConfiguration();
    private final Player reader = mock(Player.class);
    private final World world = mock(World.class);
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
        when(hitbox.isValid()).thenReturn(true);
        when(hitbox.getLocation()).thenReturn(new Location(world, 1, 64, 4));
        when(reader.getEyeLocation()).thenReturn(new Location(world, 1, 65, 1));
        when(reader.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.rayTrace(any(), any(), eq(5.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any()))
                .thenReturn(new RayTraceResult(new Vector(1, 64.4, 4), hitbox));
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

    private ItemStack prepareIndex(int turns, ItemStack lower) {
        config.set("book-pile-index", true);
        config.set("read-placed-books", true);
        config.set("read-indexed-books", true);
        var paper = mock(ItemStack.class);
        when(paper.getType()).thenReturn(Material.PAPER);
        var feathers = mock(ItemStack.class);
        when(feathers.getType()).thenReturn(Material.FEATHER);
        when(feathers.getAmount()).thenReturn(turns);
        when(inventory.getItemInOffHand()).thenReturn(feathers);
        var group = mock(PlacedStack.class);
        when(group.books()).thenReturn(true);
        when(group.items()).thenReturn(List.of(lower, mock(ItemStack.class), mock(ItemStack.class), book));
        doReturn(group).when(items).displayAt(hitbox);
        doReturn(new PlacedItems.HoverTarget(null, book, 4)).when(items).hoverTarget(hitbox);
        return paper;
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void offhandFeathersUseTheIndexTurnNumberAndLeaveThePileIntact(int turns) {
        var paper = prepareIndex(turns, mock(ItemStack.class));
        var pile = items.displayAt(hitbox);
        var selected = pile.items().get(3 - turns);
        var selectedCopy = mock(ItemStack.class);
        when(selected.getType()).thenReturn(Material.WRITTEN_BOOK);
        when(selected.clone()).thenReturn(selectedCopy);
        when(book.getType()).thenReturn(Material.BOOK);
        assertTrue(items.tryRead(main, paper));
        verify(reader).openBook(selectedCopy);
        verify(book, never()).clone();
        verify(pile, never()).cycleBooks(anyBoolean());
        verify(paper, never()).setAmount(anyInt());
        verify(inventory.getItemInOffHand(), never()).setAmount(anyInt());
        verify(hitbox, never()).remove();
        assertFalse(Files.exists(folder.resolve("potions.yml")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"read-indexed-books", "read-placed-books", "book-pile-index", "world-displays",
            "wall", "spectator", "hidden", "untracked", "concealed", "draft", "missing", "unsupported", "zero", "four", "stack"})
    void unavailableIndexReadsNeverTakeOrOpenAnyBook(String reason) {
        var lower = mock(ItemStack.class);
        when(lower.getType()).thenReturn(Material.WRITTEN_BOOK);
        var paper = prepareIndex(switch (reason) {
            case "zero" -> 0;
            case "four" -> 4;
            case "stack" -> 64;
            default -> 3;
        }, lower);
        switch (reason) {
            case "wall" -> when(world.rayTrace(any(), any(), anyDouble(), any(), anyBoolean(), anyDouble(), any()))
                    .thenReturn(new RayTraceResult(new Vector(1, 65, 2), mock(Block.class), BlockFace.NORTH));
            case "spectator" -> when(reader.getGameMode()).thenReturn(GameMode.SPECTATOR);
            case "hidden" -> components.when(() -> ItemComponents.hidesName(lower)).thenReturn(true);
            case "untracked" -> when(hitbox.isTrackedBy(reader)).thenReturn(false);
            case "concealed" -> when(reader.canSee(hitbox)).thenReturn(false);
            case "draft" -> when(lower.getType()).thenReturn(Material.WRITABLE_BOOK);
            case "missing" -> doReturn(null).when(items).displayAt(hitbox);
            case "unsupported" -> doReturn(null).when(items).hoverTarget(hitbox);
            case "zero", "four", "stack" -> {}
            default -> config.set(reason, false);
        }
        assertTrue(items.tryRead(main, paper));
        verify(lower, never()).clone();
        verify(book, never()).clone();
        verify(reader, never()).openBook(any(ItemStack.class));
        verify(hitbox, never()).remove();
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
    void aNormalPickupDoesNotRequireASecondTrace() {
        config.set("read-placed-books", true);
        when(book.getType()).thenReturn(Material.BOOK);
        assertFalse(items.tryRead(main, empty));
        verifyNoInteractions(world);
    }

    @ParameterizedTest
    @ValueSource(strings = {"dead", "spectator", "unsent", "removed", "remote", "wall", "another pile"})
    void unverifiedReadersCannotOpenAPileOrFallThroughToPickup(String reason) {
        config.set("read-placed-books", true);
        switch (reason) {
            case "dead" -> when(reader.isDead()).thenReturn(true);
            case "spectator" -> when(reader.getGameMode()).thenReturn(GameMode.SPECTATOR);
            case "unsent" -> when(reader.isChunkSent(0L)).thenReturn(false);
            case "removed" -> when(hitbox.isValid()).thenReturn(false);
            case "remote" -> when(reader.getEyeLocation()).thenReturn(new Location(world, 1, 65, 13));
            case "wall" -> when(world.rayTrace(any(), any(), anyDouble(), any(), anyBoolean(), anyDouble(), any()))
                    .thenReturn(new RayTraceResult(new Vector(1, 65, 2), mock(Block.class), BlockFace.NORTH));
            case "another pile" -> when(world.rayTrace(any(), any(), anyDouble(), any(), anyBoolean(), anyDouble(), any()))
                    .thenReturn(new RayTraceResult(new Vector(1, 65, 2), mock(Interaction.class)));
        }
        assertTrue(items.tryRead(main, empty));
        verify(reader, never()).openBook(any(ItemStack.class));
        verify(book, never()).clone();
        verify(hitbox, never()).remove();
    }

    @Test
    void aHiddenSignedBookCannotBeReadOrAccidentallyPickedUp() {
        config.set("read-placed-books", true);
        components.when(() -> ItemComponents.hidesName(book)).thenReturn(true);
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
