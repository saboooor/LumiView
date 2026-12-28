package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Furnace;
import org.bukkit.entity.Player;
import org.bukkit.inventory.FurnaceInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

class FuelReadingTest extends ItemComponentFixture {
    private final Player player = mock(Player.class);
    private final World world = mock(World.class);
    private final Block block = mock(Block.class);
    private final Furnace furnace = mock(Furnace.class);
    private final ItemStack held = mock(ItemStack.class), sample = mock(ItemStack.class);
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final FuelReading tool = new FuelReading(labels);

    @BeforeEach
    void setup() {
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getWorld()).thenReturn(world);
        when(player.getEyeLocation()).thenReturn(new Location(world, 3.5, 71.5, 2));
        when(player.isOnline()).thenReturn(true);
        when(player.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.rayTrace(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any()))
                .thenReturn(new RayTraceResult(new Vector(3.5, 71.5, 5), block, BlockFace.NORTH));
        when(block.getLocation()).thenReturn(new Location(world, 3, 71, 5));
        when(block.getType()).thenReturn(Material.FURNACE);
        when(block.getState(false)).thenReturn(furnace);
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(sample);
        when(held.getType()).thenReturn(Material.CLOCK);
        when(sample.getAmount()).thenReturn(2);
        components.when(() -> ItemComponents.fuelSample(sample)).thenReturn(true);
        components.when(() -> ItemComponents.burnDuration(sample)).thenReturn(1600);
    }

    @ParameterizedTest
    @CsvSource({"FURNACE,1600,2m 40s,16", "SMOKER,1600,1m 20s,16", "BLAST_FURNACE,1600,1m 20s,16",
            "FURNACE,50,5s,0 + 100 ticks", "FURNACE,4001,6m 41s,40 + 2 ticks", "SMOKER,4001,3m 20s,40"})
    void countsTheWholeStackAtTheTargetSpeed(Material type, int base, String time, String cooks) {
        when(block.getType()).thenReturn(type);
        components.when(() -> ItemComponents.burnDuration(sample)).thenReturn(base);
        tool.inspect(player, held);
        var text = ArgumentCaptor.forClass(Component.class);
        verify(labels).showPrivateText(same(player), eq(new Location(world, 3.5, 71.5, 4.9)), text.capture(), eq(100));
        assertEquals("Fuel × 2 · " + time + "\nStandard cooks · " + cooks,
                PlainTextComponentSerializer.plainText().serialize(text.getValue()));
        verify(furnace, never()).getInventory();
        verify(furnace, never()).getSnapshotInventory();
        verify(sample, never()).setAmount(anyInt());
    }

    @Test
    void showsActiveBatchShortfallWithoutCountingQueuedFuel() {
        var contents = mock(FurnaceInventory.class);
        var input = mock(ItemStack.class);
        when(furnace.getBurnTime()).thenReturn((short) 1551);
        when(furnace.getCookTime()).thenReturn((short) 50);
        when(furnace.getCookTimeTotal()).thenReturn(200);
        when(furnace.getSnapshotInventory()).thenReturn(contents);
        when(contents.getSmelting()).thenReturn(input);
        when(input.getAmount()).thenReturn(10);
        components.when(() -> ItemComponents.burnDuration(sample)).thenReturn(50);
        components.when(() -> ItemComponents.hidesName(input)).thenReturn(false, true);
        tool.inspect(player, held);
        tool.inspect(player, held);
        var text = ArgumentCaptor.forClass(Component.class);
        verify(labels, times(2)).showPrivateText(same(player), any(), text.capture(), eq(100));
        var plain = PlainTextComponentSerializer.plainText();
        String standard = "Fuel × 2 · 5s\nStandard cooks · 0 + 100 ticks";
        assertEquals(standard + "\nBatch × 10 · Needs 8 fuel\nOffhand short by 6",
                plain.serialize(text.getAllValues().getFirst()));
        assertEquals(standard, plain.serialize(text.getValue()));
        verify(contents, times(2)).getSmelting();
        verifyNoMoreInteractions(contents);
    }

    @ParameterizedTest
    @CsvSource({"200,199,1,1,50,1", "200,199,2,1,50,0", "200,50,1551,10,50,8",
            "200,50,1550,10,50,9", "37,8,29,3,25,3", "100,1,800,10,800,1",
            "2147483647,1,2,64,1,137438953406"})
    void extraPiecesAccountForRemainingBurnAndActualRecipeDuration(int total, int progress, int burn, int count,
                                                                   int fuel, long expected) {
        var contents = mock(FurnaceInventory.class);
        var input = mock(ItemStack.class);
        when(furnace.getBurnTime()).thenReturn((short) burn);
        when(furnace.getCookTime()).thenReturn((short) progress);
        when(furnace.getCookTimeTotal()).thenReturn(total);
        when(furnace.getSnapshotInventory()).thenReturn(contents);
        when(contents.getSmelting()).thenReturn(input);
        when(input.getAmount()).thenReturn(count);
        var batch = ProcessingTimers.batch(furnace);
        String text = PlainTextComponentSerializer.plainText().serialize(FuelReading.requirements(batch, fuel, Integer.MAX_VALUE));
        String message = expected == 0 ? "Current burn covers all" : "Needs " + expected + " fuel";
        assertEquals("Batch × " + count + " · " + message
                + (expected > Integer.MAX_VALUE ? "\nOffhand short by " + (expected - Integer.MAX_VALUE) : ""), text);
    }

    @Test
    void unavailableAndConcealedFuelsStayQuiet() {
        components.when(() -> ItemComponents.burnDuration(sample)).thenReturn(0);
        tool.inspect(player, held);
        components.when(() -> ItemComponents.fuelSample(sample)).thenReturn(false);
        tool.inspect(player, held);
        verify(block, times(1)).getState(false);
        verifyNoInteractions(labels);
    }

    @Test
    void ignoresSpectatorsOtherToolsUnsentChunksAndUnrelatedBlocks() {
        when(player.getGameMode()).thenReturn(GameMode.SPECTATOR, GameMode.SURVIVAL);
        tool.inspect(player, held);
        when(held.getType()).thenReturn(Material.PAPER, Material.CLOCK);
        tool.inspect(player, held);
        when(player.isChunkSent(0L)).thenReturn(false, true);
        tool.inspect(player, held);
        when(block.getType()).thenReturn(Material.CHEST);
        tool.inspect(player, held);
        verify(block, never()).getState(false);
        verifyNoInteractions(labels);
    }

    @Test
    void skipsLockedOrReplacedFurnacesBeforeResolvingTheSample() {
        when(furnace.isLocked()).thenReturn(true);
        tool.inspect(player, held);
        when(block.getState(false)).thenReturn(null);
        tool.inspect(player, held);
        components.verify(() -> ItemComponents.burnDuration(sample), never());
        verifyNoInteractions(labels);
    }

    @Test
    void longProviderDurationsDoNotOverflowWhenCountingAStack() {
        String text = PlainTextComponentSerializer.plainText().serialize(FuelReading.reading(64, Integer.MAX_VALUE, 200));
        assertTrue(text.endsWith("687194767 + 8 ticks"), text);
    }
}
