package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.destroystokyo.paper.ClientOption;
import io.papermc.paper.datacomponent.item.WritableBookContent;
import io.papermc.paper.text.Filtered;
import java.util.AbstractList;
import java.util.List;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WaypointBookTest extends ItemComponentFixture {
    private final Player player = mock(Player.class);
    private final World world = mock(World.class);
    private final WorldBorder border = mock(WorldBorder.class);
    private final ItemStack book = mock(ItemStack.class);
    private final WritableBookContent draft = mock(WritableBookContent.class);

    @BeforeEach
    void setup() {
        when(player.getWorld()).thenReturn(world);
        when(world.getWorldBorder()).thenReturn(border);
        when(border.isInside(any())).thenReturn(true);
        when(world.getMinHeight()).thenReturn(-64);
        when(world.getMaxHeight()).thenReturn(320);
        when(book.getType()).thenReturn(Material.WRITABLE_BOOK);
        components.when(() -> ItemComponents.draft(book)).thenReturn(draft);
    }

    private CompassGuide.Signal read(String text) {
        when(draft.pages()).thenReturn(List.of(Filtered.of(text, null)));
        return WaypointBook.read(player, book, 1);
    }

    @Test
    void readsOnlyTheChosenFilteredFirstLineAndTrimsUntrustedCaptions() {
        when(player.getClientOption(ClientOption.TEXT_FILTERING_ENABLED)).thenReturn(true, false);
        when(draft.pages()).thenReturn(List.of(Filtered.of("other", null),
                Filtered.of("@1 77 9 Private", "  @ -123 -64 +57 North§  Gate\u202E \r\n@3 45 6 Extra")));
        var signal = WaypointBook.read(player, book, 2);
        assertEquals(Material.WRITABLE_BOOK, signal.tool());
        assertEquals("#2 North Gate", signal.name());
        assertEquals(new Location(world, -123, -64, 57), signal.target());
        assertEquals("#2 Private", WaypointBook.read(player, book, 2).name());
        assertEquals("Waypoint 1", read("@-15 319 44").name());
        assertEquals("#1 " + "🌲".repeat(24) + "…", read("@2 65 7 " + "🌲".repeat(26)).name());
        verify(world, never()).getChunkAt(anyInt(), anyInt());
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }

    @Test
    void doesNotReadOtherPagesEvenIfTheFilteredOneHasNoLocation() {
        when(player.getClientOption(ClientOption.TEXT_FILTERING_ENABLED)).thenReturn(true);
        when(draft.pages()).thenReturn(new AbstractList<>() {
            @Override public int size() { return 80; }
            @Override public Filtered<String> get(int index) {
                assertEquals(63, index);
                return Filtered.of("@1 64 3", "filtered");
            }
        });
        assertNull(WaypointBook.read(player, book, 64));
        assertNull(WaypointBook.read(player, book, 65));
        assertNull(WaypointBook.read(player, book, 0));
        verifyNoInteractions(border);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Camp", "@1 2", "1 2 3", "notes\n@1 64 3", "\n@1 64 3",
            "@1, 2, 3", "@1e4 64 3", "@1 64 3.4", "@1 --2 6", "@1 320 3", "@1 -65 3",
            "@2147483648 65 3", "@-999999999 64 0", "@1 65 １２３", "?16x =stone"})
    void invalidCoordinatesNeverReachTheBorderOrAnyChunk(String text) {
        assertNull(read(text));
        verifyNoInteractions(border);
        verify(player, never()).getLocation();
    }

    @Test
    void aMissingPageOrOutOfBorderMarkCannotRedirectThePlayer() {
        assertNull(read("@1 65 3 " + "a".repeat(200)));
        assertNull(WaypointBook.read(player, book, 2));
        var personal = mock(WorldBorder.class);
        when(player.getWorldBorder()).thenReturn(personal);
        assertNull(read("@1 65 3"));
        when(personal.isInside(any())).thenReturn(true);
        when(border.isInside(any())).thenReturn(false);
        assertNull(read("@1 65 3"));
        verify(personal, times(1)).isInside(any());
        components.when(() -> ItemComponents.draft(book)).thenReturn(null);
        assertNull(WaypointBook.read(player, book, 1));
    }

    @Test
    void aCopyFloorsFeetAndRoundTripsTheExactMarkerCaption() {
        var feet = new Location(world, -1.1, 73.9, -.01);
        var here = WaypointBook.note(player, feet, null, "Your position");
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("Your position · [Copy waypoint]", plain.serialize(here));
        var button = here.children().getLast();
        assertEquals(ClickEvent.copyToClipboard("@-2 73 -1"), button.clickEvent());
        assertNotNull(button.hoverEvent());
        assertEquals(feet.toBlockLocation(), read(((ClickEvent.Payload.Text) button.clickEvent().payload()).value()).target());
        assertEquals(-1.1, feet.getX());
        var mark = new Location(world, 29_999_983, -64, -29_999_984);
        var note = WaypointBook.note(player, mark, "Lodge 🌲", "Spyglass marker");
        String line = ((ClickEvent.Payload.Text) note.children().getLast().clickEvent().payload()).value();
        assertEquals("@29999983 -64 -29999984 Lodge 🌲", line);
        assertEquals("#1 Lodge 🌲", read(line).name());
        assertEquals(mark, read(line).target());
    }

    @Test
    void invalidLocationsNeverOfferClickableCoordinates() {
        var other = mock(World.class);
        var spot = new Location(world, 25, 65, -31);
        when(border.isInside(any())).thenReturn(false);
        for (var location : List.of(spot, new Location(other, 0, 64, 0), new Location(world, 0, 320, 0))) {
            var reply = WaypointBook.note(player, location, "Camp", "Your position");
            assertTrue(reply.children().isEmpty());
            assertNull(reply.clickEvent());
            assertNull(reply.hoverEvent());
        }
        verifyNoInteractions(other);
    }

    @Test
    void onlyAnExposedBookAndFeatherAskForCoordinates() {
        var labels = mock(ActivityLabels.class);
        var tool = new WaypointBook(labels, null);
        var inventory = mock(PlayerInventory.class);
        var other = mock(ItemStack.class);
        when(inventory.getItemInOffHand()).thenReturn(other);
        when(player.getInventory()).thenReturn(inventory);
        when(other.getType()).thenReturn(Material.PAPER, Material.FEATHER);
        tool.inspect(player, book);
        components.when(() -> ItemComponents.hidesName(book)).thenReturn(true, false);
        tool.inspect(player, book);
        components.when(() -> ItemComponents.hidesName(other)).thenReturn(true, false);
        tool.inspect(player, book);
        when(book.getType()).thenReturn(Material.WRITTEN_BOOK);
        tool.inspect(player, book);
        components.verify(() -> ItemComponents.draft(book), never());
        verifyNoInteractions(world, labels);
    }
}
