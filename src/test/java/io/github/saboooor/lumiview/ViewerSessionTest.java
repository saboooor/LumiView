package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Beacon;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.mockito.Spy;

class ViewerSessionTest extends ItemComponentFixture {
    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
    private final World world = mock(World.class);
    private final UUID id = UUID.randomUUID();
    @Spy private final TileDisplayLabels tiles = new TileDisplayLabels(sender);
    @Spy private final ActivityLabels activity = new ActivityLabels(null, sender);
    @Mock private DroppedItemLabels drops;
    @Mock private FurnaceLabels furnaces;
    @Mock private BrewingStandLabels stands;
    @Mock private WorkstationLabels stations;
    @InjectMocks private final LumiViewPlugin plugin = mock(LumiViewPlugin.class);
    private AutoCloseable mocks;

    @BeforeEach
    void setup() {
        mocks = MockitoAnnotations.openMocks(this);
        doCallRealMethod().when(plugin).onQuit(any());
        doCallRealMethod().when(plugin).onWorldChange(any());
        when(sender.nextEntityId()).thenReturn(17, 18);
    }

    @AfterEach
    void cleanup() throws Exception {
        HologramGroup.clear();
        mocks.close();
    }

    private Player viewer(UUID uuid) {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(uuid);
        when(player.isChunkSent(Chunk.getChunkKey(0, 0))).thenReturn(true);
        when(player.getEyeLocation()).thenReturn(new Location(world, 8, 65, 11));
        return player;
    }

    @Test
    void immediateReconnectRespawnsAnUnchangedLabelOnlyForTheNewClient() {
        Block block = mock(Block.class);
        Beacon beacon = mock(Beacon.class);
        when(beacon.getTier()).thenReturn(2);
        when(block.getState()).thenReturn(beacon);
        when(block.getState(false)).thenReturn(beacon);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.getBlockAt(any(Location.class))).thenReturn(block);
        Player first = viewer(id);
        Player other = viewer(UUID.randomUUID());
        when(world.getPlayers()).thenReturn(List.of(first, other));
        tiles.track(new Location(world, 8, 64, 8));
        tiles.refresh();
        verify(sender, times(2)).spawnText(any(), eq(17), any(), any(), any(), anyInt(), anyFloat(), anyFloat(), any());
        clearInvocations(sender);

        PlayerQuitEvent quit = mock(PlayerQuitEvent.class);
        when(quit.getPlayer()).thenReturn(first);
        plugin.onQuit(quit);
        Player reconnect = viewer(id);
        when(world.getPlayers()).thenReturn(List.of(reconnect, other));
        tiles.refresh();
        tiles.refresh();
        verify(sender).spawnText(same(reconnect), eq(17), any(), any(), any(), anyInt(), anyFloat(), anyFloat(), any());
        verifyNoMoreInteractions(sender);
        verify(drops).forgetViewer(id);
        verify(furnaces).forgetViewer(id);
        verify(stands).forgetViewer(id);
        verify(stations).forgetViewer(id);
    }

    @Test
    void expiredActivityNeverSendsOldPacketsToAReconnectedViewer() {
        Player first = viewer(id);
        Player other = viewer(UUID.randomUUID());
        Location key = new Location(world, 8, 64, 8);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.getPlayersSeeingChunk(0, 0)).thenReturn(List.of(first, other));
        activity.showText(key, key, Component.text("Note"), 2);
        activity.showPrivateText(first, key, Component.text("Private"), 2);
        verify(sender, times(3)).spawnText(any(), anyInt(), any(), any(), any(), anyInt(), anyFloat(), anyFloat(), any());
        clearInvocations(sender);

        PlayerQuitEvent quit = mock(PlayerQuitEvent.class);
        when(quit.getPlayer()).thenReturn(first);
        plugin.onQuit(quit);
        Player reconnect = viewer(id);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(reconnect);
            bukkit.when(() -> Bukkit.getPlayer(other.getUniqueId())).thenReturn(other);
            activity.refresh();
            activity.disable();
            verify(sender).destroy(other, 17);
            verifyNoMoreInteractions(sender);
        }
    }

    @Test
    void worldChangesResetClientEntitiesWithoutChangingPersonalVisibility() {
        Player player = viewer(id);
        PlayerChangedWorldEvent change = mock(PlayerChangedWorldEvent.class);
        when(change.getPlayer()).thenReturn(player);
        HologramGroup.GLOBAL.setHidden(player, true);
        plugin.onWorldChange(change);
        assertFalse(HologramGroup.GLOBAL.visibleTo(player));
        verify(activity).forgetViewer(id);
        verify(tiles).forgetViewer(id);
        verify(stations).forgetViewer(id);
        verify(drops).forgetViewer(id);
        verify(furnaces).forgetViewer(id);
        verify(stands).forgetViewer(id);
    }

    @Test
    void roundTripBetweenHoverRefreshesNeedsAFreshEntity() {
        Player player = viewer(id);
        HoverLabels hovers = new HoverLabels(plugin, null, sender);
        ItemStack item = mock(ItemStack.class);
        when(item.clone()).thenReturn(item);
        when(item.isSimilar(item)).thenReturn(true);
        when(item.computeTooltipLines(any(), same(player))).thenReturn(List.of(Component.text("Book")));
        var target = new HoverLabels.Target(new Location(world, 8, 65, 8), item, 2);
        hovers.update(player, target);
        PlayerChangedWorldEvent change = mock(PlayerChangedWorldEvent.class);
        when(change.getPlayer()).thenReturn(player);
        hovers.changeWorld(change);
        hovers.update(player, target);
        verify(sender).spawnText(same(player), eq(18), any(), any(), any(), anyInt(), anyFloat(), anyFloat(), any());
        verify(sender, never()).destroy(any(), anyInt());
    }
}
