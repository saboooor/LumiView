package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.datacomponent.item.WritableBookContent;
import io.papermc.paper.datacomponent.item.WrittenBookContent;
import io.papermc.paper.text.Filtered;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Beacon;
import org.bukkit.block.Beehive;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Jukebox;
import org.bukkit.block.Lectern;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

class TileDisplayLabelsTest {
    @Test
    void onlyChecksForSmokeWhileHoneyIsFullAndClearsTheHintAfterHarvest() {
        World world = mock(World.class);
        Location base = new Location(world, 2, 64, 4);
        Beehive hive = mock(Beehive.class);
        var data = mock(org.bukkit.block.data.type.Beehive.class);
        when(hive.getBlockData()).thenReturn(data);
        when(hive.getMaxEntities()).thenReturn(3);
        when(data.getFacing()).thenReturn(BlockFace.EAST);
        when(data.getMaximumHoneyLevel()).thenReturn(5);
        when(data.getHoneyLevel()).thenReturn(4, 5, 0);
        when(hive.isSedated()).thenReturn(true);

        var before = TileDisplayLabels.snapshot(hive, base);
        verify(hive, never()).isSedated();
        var full = TileDisplayLabels.snapshot(hive, base);
        var harvested = TileDisplayLabels.snapshot(hive, base);
        verify(hive).isSedated();
        Component bees = Component.text("0/3 bees", NamedTextColor.YELLOW).append(Component.text(" · ", NamedTextColor.GRAY));
        assertEquals(bees.append(Component.text("Honey 4/5", NamedTextColor.GOLD)), before.text());
        assertEquals(bees.append(Component.text("Honey 5/5", NamedTextColor.GOLD))
                .append(Component.newline()).append(Component.text("Smoke detected", NamedTextColor.GREEN)), full.text());
        assertEquals(bees.append(Component.text("Honey 0/5", NamedTextColor.GOLD)), harvested.text());
        assertEquals(before.textLoc(), full.textLoc());
        assertSame(world, harvested.textLoc().getWorld());
    }

    @Test
    void distinguishesAnUpgradedBeaconFromTwoSeparatePowers() {
        var tier = Component.text("Tier 4", NamedTextColor.AQUA)
                .append(Component.text(" · Range 50", NamedTextColor.GRAY)).append(Component.newline());
        var speed = Component.translatable("effect.minecraft.speed", NamedTextColor.WHITE);
        var regen = Component.translatable("effect.minecraft.regeneration", NamedTextColor.WHITE);
        var upgraded = Component.translatable("potion.withAmplifier", NamedTextColor.WHITE, speed,
                Component.translatable("potion.potency.1", "2"));
        assertEquals(tier.append(upgraded), TileDisplayLabels.beaconText(4, 50,
                TileDisplayLabels.beaconEffect("effect.minecraft.speed", 1), null));
        assertEquals(tier.append(speed).append(Component.text(" + ", NamedTextColor.GRAY)).append(regen),
                TileDisplayLabels.beaconText(4, 50, TileDisplayLabels.beaconEffect("effect.minecraft.speed", 0),
                        TileDisplayLabels.beaconEffect("effect.minecraft.regeneration", 0)));
    }

    @Test
    void readsCustomBeaconRangeAndOmitsItWhenThePyramidIsInactive() {
        var beacon = mock(Beacon.class);
        var base = new Location(mock(World.class), 8, 64, 8);
        assertNull(TileDisplayLabels.snapshot(beacon, base));
        when(beacon.getTier()).thenReturn(2);
        when(beacon.getEffectRange()).thenReturn(12.5, Double.NaN);
        var tier = Component.text("Tier 2", NamedTextColor.AQUA);
        assertEquals(tier.append(Component.text(" · Range 12.5", NamedTextColor.GRAY)),
                TileDisplayLabels.snapshot(beacon, base).text());
        assertEquals(tier, TileDisplayLabels.snapshot(beacon, base).text());
        assertEquals(Component.text("Tier 0", NamedTextColor.AQUA),
                TileDisplayLabels.beaconText(0, 10, null, null));
    }

    @Test
    void buildsSnapshotsForBeaconJukeboxBeehiveAndLectern() {
        World world = mock(World.class);
        Location base = new Location(world, 2, 64, 4);

        Beacon beacon = mock(Beacon.class);
        when(beacon.getTier()).thenReturn(4);
        when(beacon.getEffectRange()).thenReturn(50d);
        var beaconSnap = TileDisplayLabels.snapshot(beacon, base);
        assertNotNull(beaconSnap);
        assertNull(beaconSnap.item());
        assertEquals(Display.Billboard.CENTER, beaconSnap.billboard());
        assertEquals(Component.text("Tier 4", NamedTextColor.AQUA)
                .append(Component.text(" · Range 50", NamedTextColor.GRAY)), beaconSnap.text());

        Jukebox jukebox = mock(Jukebox.class);
        ItemStack disc = mock(ItemStack.class);
        when(disc.isEmpty()).thenReturn(false);
        when(disc.effectiveName()).thenReturn(Component.text("Pigstep"));
        when(jukebox.isPlaying()).thenReturn(true);
        when(jukebox.getRecord()).thenReturn(disc);
        var jukeboxSnap = TileDisplayLabels.snapshot(jukebox, base);
        assertNotNull(jukeboxSnap);
        assertSame(disc, jukeboxSnap.item());
        assertEquals(Component.text("Pigstep"), jukeboxSnap.text());

        Beehive beehive = mock(Beehive.class);
        var hiveData = mock(org.bukkit.block.data.type.Beehive.class);
        when(hiveData.getFacing()).thenReturn(BlockFace.SOUTH);
        when(hiveData.getHoneyLevel()).thenReturn(5);
        when(hiveData.getMaximumHoneyLevel()).thenReturn(5);
        when(beehive.getBlockData()).thenReturn(hiveData);
        when(beehive.getEntityCount()).thenReturn(3);
        when(beehive.getMaxEntities()).thenReturn(3);
        var hiveSnap = TileDisplayLabels.snapshot(beehive, base);
        assertNotNull(hiveSnap);
        assertEquals(Display.Billboard.FIXED, hiveSnap.billboard());
        assertEquals(Component.text("3/3 bees", NamedTextColor.YELLOW)
                .append(Component.text(" · ", NamedTextColor.GRAY))
                .append(Component.text("Honey 5/5", NamedTextColor.GOLD))
                .append(Component.newline()).append(Component.text("No smoke", NamedTextColor.RED)), hiveSnap.text());

        Lectern lectern = mock(Lectern.class);
        Inventory lecternInv = mock(Inventory.class);
        ItemStack book = mock(ItemStack.class);
        when(book.isEmpty()).thenReturn(false);
        when(book.effectiveName()).thenReturn(Component.text("Journal"));
        when(lectern.getInventory()).thenReturn(lecternInv);
        when(lecternInv.getItem(0)).thenReturn(book);
        when(lectern.getPage()).thenReturn(2);
        try (var components = mockStatic(ItemComponents.class)) {
            var lecternSnap = TileDisplayLabels.snapshot(lectern, base);
            assertNotNull(lecternSnap);
            assertEquals(Component.text("Journal").append(Component.text(" · p.3", NamedTextColor.GRAY)),
                    lecternSnap.text());
            components.verify(() -> ItemComponents.draft(book));
        }
    }

    @Test
    void showsCurrentAndTotalLecternPagesForWritableAndSignedBooks() {
        World world = mock(World.class);
        Location base = new Location(world, 1, 64, 2);
        Lectern lectern = mock(Lectern.class);
        Inventory inventory = mock(Inventory.class);
        when(lectern.getInventory()).thenReturn(inventory);
        assertNull(TileDisplayLabels.snapshot(lectern, base));
        ItemStack item = mock(ItemStack.class);
        Component name = Component.text("Trail log", NamedTextColor.GOLD);
        when(item.effectiveName()).thenReturn(name);
        when(inventory.getItem(0)).thenReturn(item);
        var signed = mock(WrittenBookContent.class);
        var draft = mock(WritableBookContent.class);
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.writtenBook(item)).thenReturn(null, signed);
            components.when(() -> ItemComponents.draft(item)).thenReturn(draft);
            when(draft.pages()).thenReturn(Collections.nCopies(12, null));
            when(signed.pages()).thenReturn(Collections.nCopies(12, null)).thenReturn(List.of());
            when(signed.title()).thenReturn(Filtered.of("Trail log", null));
            when(lectern.getPage()).thenReturn(0, 11, 2);
            assertEquals(name.append(Component.text(" · p.1/12", NamedTextColor.GRAY)),
                    TileDisplayLabels.snapshot(lectern, base).text());
            assertEquals(name.append(Component.text(" · p.12/12", NamedTextColor.GRAY)),
                    TileDisplayLabels.snapshot(lectern, base).text());
            assertEquals(name.append(Component.text(" · p.3", NamedTextColor.GRAY)),
                    TileDisplayLabels.snapshot(lectern, base).text());
            verify(draft).pages();
            verify(signed, times(2)).pages();
            verify(signed, times(2)).title();
            verifyNoMoreInteractions(signed, draft);
            verify(item, never()).getItemMeta();
            verify(item, never()).hasItemMeta();
        }
    }

    @Test
    void aBookWithBothComponentsUsesTheSignedCountWithoutInspectingTheDraft() {
        var lectern = mock(Lectern.class);
        var inventory = mock(Inventory.class);
        var book = mock(ItemStack.class);
        when(lectern.getInventory()).thenReturn(inventory);
        when(inventory.getItem(0)).thenReturn(book);
        when(book.effectiveName()).thenReturn(Component.text("Finished"));
        try (var components = mockStatic(ItemComponents.class)) {
            var signed = mock(WrittenBookContent.class);
            components.when(() -> ItemComponents.writtenBook(book)).thenReturn(signed);
            when(signed.pages()).thenReturn(Collections.nCopies(7, null));
            when(signed.title()).thenReturn(Filtered.of("Finished", null));
            var result = TileDisplayLabels.snapshot(lectern, new Location(null, 1, 2, 3));
            assertEquals(Component.text("Finished").append(Component.text(" · p.1/7", NamedTextColor.GRAY)), result.text());
            components.verify(() -> ItemComponents.draft(book), never());
            verify(signed).pages();
            verify(signed).title();
            verifyNoMoreInteractions(signed);
        }
    }

    @Test
    void aSharedLecternLabelCannotShowTheRawTitleBehindAFilter() {
        var lectern = mock(Lectern.class);
        var inventory = mock(Inventory.class);
        var book = mock(ItemStack.class);
        var base = new Location(null, 1, 2, 3);
        when(lectern.getInventory()).thenReturn(inventory);
        when(inventory.getItem(0)).thenReturn(book);
        when(book.effectiveName()).thenReturn(Component.text("Restricted"));
        var signed = mock(WrittenBookContent.class);
        when(signed.pages()).thenReturn(Collections.nCopies(3, null));
        when(signed.title()).thenReturn(Filtered.of("Restricted", "Visible"))
                .thenReturn(Filtered.of("Restricted", ""));
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.writtenBook(book)).thenReturn(signed);
            var progress = Component.text(" · p.1/3", NamedTextColor.GRAY);
            assertEquals(Component.text("Visible").append(progress), TileDisplayLabels.snapshot(lectern, base).text());
            assertEquals(Component.translatable("item.minecraft.written_book").append(progress),
                    TileDisplayLabels.snapshot(lectern, base).text());
            var name = Component.text("Library", NamedTextColor.GREEN);
            components.when(() -> ItemComponents.customName(book)).thenReturn(name);
            assertEquals(name.append(progress), TileDisplayLabels.snapshot(lectern, base).text());
            verify(book, never()).effectiveName();
            components.verify(() -> ItemComponents.writtenBook(book), times(3));
            components.verify(() -> ItemComponents.draft(book), never());
        }
    }

    @Test
    void spawnsJukeboxDiscAndTextAndRespectsViewerToggle() {
        PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(30, 31);
        TileDisplayLabels labels = new TileDisplayLabels(sender);

        World world = mock(World.class);
        Location base = new Location(world, 8, 64, 8);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        long chunkKey = Chunk.getChunkKey(0, 0);

        Block block = mock(Block.class);
        when(world.getBlockAt(any(Location.class))).thenReturn(block);
        when(world.getBlockAt(8, 64, 8)).thenReturn(block);

        Jukebox jukebox = mock(Jukebox.class);
        ItemStack disc = mock(ItemStack.class);
        when(disc.isEmpty()).thenReturn(false);
        when(disc.clone()).thenReturn(disc);
        when(disc.effectiveName()).thenReturn(Component.text("Cat"));
        when(jukebox.isPlaying()).thenReturn(true);
        when(jukebox.getRecord()).thenReturn(disc);
        when(block.getState(false)).thenReturn(jukebox);

        Player viewer = mock(Player.class), hidden = mock(Player.class);
        UUID viewerId = UUID.randomUUID(), hiddenId = UUID.randomUUID();
        when(viewer.getUniqueId()).thenReturn(viewerId);
        when(hidden.getUniqueId()).thenReturn(hiddenId);
        when(viewer.isChunkSent(chunkKey)).thenReturn(true);
        when(hidden.isChunkSent(chunkKey)).thenReturn(true);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, 8.5, 65.5, 10.0));
        when(hidden.getEyeLocation()).thenReturn(new Location(world, 8.5, 65.5, 10.0));
        when(world.getPlayers()).thenReturn(List.of(viewer, hidden));

        HologramGroup.GLOBAL.setHidden(hidden, true);
        labels.track(base);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(viewerId)).thenReturn(viewer);
            labels.refresh();

            verify(sender).spawnText(same(viewer), eq(30), any(UUID.class), eq(base.clone().add(.5, 1.46, .5)),
                    eq(Component.text("Cat")), eq(TileDisplayLabels.BACKGROUND_ARGB), eq(0f),
                    eq(TileDisplayLabels.TEXT_SCALE), eq(Display.Billboard.CENTER));
            verify(sender).spawnItem(same(viewer), eq(31), any(UUID.class), eq(base.clone().add(.5, 1.22, .5)),
                    same(disc), eq(TileDisplayLabels.DISC_SCALE), eq(Display.Billboard.CENTER));
            verify(sender, never()).spawnText(same(hidden), anyInt(), any(), any(), any(), anyInt(), anyFloat(), anyFloat(), any());

            labels.disable();
        } finally {
            HologramGroup.clear();
        }
        verify(sender).destroy(same(viewer), eq(30), eq(31));
    }

    @Test
    void replacesTheBillboardWhenSwitchingBetweenAHiveAndABeacon() {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(50, 51, 52);
        var labels = new TileDisplayLabels(sender);
        World world = mock(World.class);
        Location base = new Location(world, 8, 64, 8);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        Block block = mock(Block.class);
        when(world.getBlockAt(any(Location.class))).thenReturn(block);
        Beacon beacon = mock(Beacon.class);
        when(beacon.getTier()).thenReturn(1);
        Beehive hive = mock(Beehive.class);
        var data = mock(org.bukkit.block.data.type.Beehive.class);
        when(data.getFacing()).thenReturn(BlockFace.SOUTH);
        when(hive.getBlockData()).thenReturn(data);
        when(block.getState()).thenReturn(hive, beacon, beacon, hive);
        when(block.getState(false)).thenReturn(hive, beacon, beacon, hive);
        Player viewer = mock(Player.class);
        var id = UUID.randomUUID();
        when(viewer.getUniqueId()).thenReturn(id);
        when(viewer.isChunkSent(Chunk.getChunkKey(0, 0))).thenReturn(true);
        when(viewer.getEyeLocation()).thenReturn(base.clone().add(.5, 1.5, 3));
        when(world.getPlayers()).thenReturn(List.of(viewer));

        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(viewer);
            labels.track(base);
            labels.refresh();
            labels.refresh();
            verify(sender).destroy(viewer, 50);
            verify(sender).spawnText(same(viewer), eq(51), any(), any(), any(),
                    anyInt(), anyFloat(), anyFloat(), eq(Display.Billboard.CENTER));
            clearInvocations(sender);
            labels.refresh();
            verifyNoInteractions(sender);
            labels.refresh();
            verify(sender).destroy(viewer, 51);
            verify(sender).spawnText(same(viewer), eq(52), any(), any(), any(),
                    anyInt(), anyFloat(), anyFloat(), eq(Display.Billboard.FIXED));
        }
    }
}
