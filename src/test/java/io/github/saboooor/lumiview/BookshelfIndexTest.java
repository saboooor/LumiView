package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.destroystokyo.paper.ClientOption;
import io.papermc.paper.datacomponent.item.WrittenBookContent;
import io.papermc.paper.text.Filtered;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.ChiseledBookshelf;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ChiseledBookshelfInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

class BookshelfIndexTest extends ItemComponentFixture {
    private final Player viewer = mock(Player.class);
    private final World world = mock(World.class);
    private final Block block = mock(Block.class);
    private final ChiseledBookshelf shelf = mock(ChiseledBookshelf.class);
    private final ChiseledBookshelfInventory books = mock(ChiseledBookshelfInventory.class);
    private final org.bukkit.block.data.type.ChiseledBookshelf data = mock(org.bukkit.block.data.type.ChiseledBookshelf.class);
    private final ItemStack paper = mock(ItemStack.class);
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final YamlConfiguration config = new YamlConfiguration();
    private final RayTraceResult hit = new RayTraceResult(new Vector(2, 65, 5), block, BlockFace.NORTH);

    @BeforeEach
    void setup() {
        when(block.getType()).thenReturn(Material.CHISELED_BOOKSHELF);
        when(block.getBlockData()).thenReturn(data);
        when(data.getFacing()).thenReturn(BlockFace.NORTH);
        when(block.getState(false)).thenReturn(shelf);
        when(shelf.getInventory()).thenReturn(books);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, 2, 65, 2));
        when(viewer.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(paper.getType()).thenReturn(Material.PAPER);
        when(world.rayTraceBlocks(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false))).thenReturn(hit);
        when(world.rayTrace(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any())).thenReturn(hit);
    }

    private ItemStack occupy(int slot) {
        var book = mock(ItemStack.class);
        when(data.isSlotOccupied(slot)).thenReturn(true);
        when(books.getItem(slot)).thenReturn(book);
        return book;
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void onlyListsVisibleCoversInTheOriginalSlotsWithOrWithoutTabletopDisplays(boolean placed) {
        var top = occupy(0);
        var hidden = occupy(1);
        var bottom = occupy(5);
        var signed = mock(WrittenBookContent.class);
        when(signed.title()).thenReturn(Filtered.of("Raw", "Filtered"));
        when(viewer.getClientOption(ClientOption.TEXT_FILTERING_ENABLED)).thenReturn(true);
        components.when(() -> ItemComponents.writtenBook(top)).thenReturn(signed);
        components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
        components.when(() -> ItemComponents.customName(bottom)).thenReturn(Component.text("Journal"));
        config.set("bookshelf-index", true);
        var tool = new DisplayInspection(placed ? mock(PlacedItems.class) : null, labels, config);
        tool.inspect(viewer, paper);
        var result = ArgumentCaptor.forClass(Component.class);
        verify(labels).showPrivateText(eq(viewer), eq(new Location(world, 2, 65, 4.9)), result.capture(), eq(100));
        assertEquals("Bookshelf\nTop left · Filtered\nBottom right · Journal",
                PlainTextComponentSerializer.plainText().serialize(result.getValue()));
        verify(books).getItem(0);
        verify(books).getItem(1);
        verify(books).getItem(5);
        verifyNoMoreInteractions(books);
        verify(shelf).getInventory();
        verifyNoMoreInteractions(shelf);
        verify(signed, never()).pages();
        verify(hidden, never()).effectiveName();
        verify(viewer, never()).openBook(any(ItemStack.class));
        verify(paper, never()).setAmount(anyInt());
    }

    @Test
    void spectatorsBackFacesUnsentChunksAndDefaultSettingsNeverReadTheInventory() {
        var tool = new DisplayInspection(null, labels, config);
        tool.inspect(viewer, paper);
        config.set("bookshelf-index", true);
        when(data.getFacing()).thenReturn(BlockFace.SOUTH, BlockFace.NORTH);
        tool.inspect(viewer, paper);
        when(viewer.getGameMode()).thenReturn(GameMode.SPECTATOR, GameMode.SURVIVAL);
        tool.inspect(viewer, paper);
        when(viewer.isChunkSent(0L)).thenReturn(false);
        tool.inspect(viewer, paper);
        verify(block, never()).getState(anyBoolean());
        verifyNoInteractions(shelf, books, labels);
    }

    @Test
    void missingEmptyAndFullyConcealedEntriesLeaveNoHeading() {
        var hidden = occupy(2);
        components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
        when(data.isSlotOccupied(3)).thenReturn(true);
        when(occupy(4).isEmpty()).thenReturn(true);
        assertNull(BookReading.shelfIndex(viewer, hit));
        components.verify(() -> ItemComponents.writtenBook(any()), never());
        components.verify(() -> ItemComponents.draft(any()), never());
    }
}
