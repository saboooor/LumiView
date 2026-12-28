package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.destroystokyo.paper.ClientOption;
import io.papermc.paper.datacomponent.item.WrittenBookContent;
import io.papermc.paper.text.Filtered;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;
import org.junit.jupiter.api.Test;

class BookIndexTest {
    private final Player reader = mock(Player.class);
    private final ItemStack first = mock(ItemStack.class);
    private final ItemStack second = mock(ItemStack.class);
    private final ItemStack hidden = mock(ItemStack.class);
    private final ItemStack top = mock(ItemStack.class);

    @Test
    void keepsTurnNumbersAndTheOriginalOrderWithoutLookingAtPagesOrAuthors() {
        var pile = List.of(first, second, hidden, top);
        var signed = mock(WrittenBookContent.class);
        when(signed.title()).thenReturn(Filtered.of("Original", "Edited"));
        when(reader.getClientOption(ClientOption.TEXT_FILTERING_ENABLED)).thenReturn(true, false);
        when(top.effectiveName()).thenReturn(Component.text("Book"));
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.customName(first)).thenReturn(Component.text("Journal"));
            components.when(() -> ItemComponents.writtenBook(second)).thenReturn(signed);
            components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
            var plain = PlainTextComponentSerializer.plainText();
            assertEquals("Book pile · feather turns\nTop · Book\n2 · Edited\n3 · Journal",
                    plain.serialize(BookReading.index(reader, pile)));
            assertTrue(plain.serialize(BookReading.index(reader, pile)).contains("2 · Original"));
            components.verify(() -> ItemComponents.customName(hidden), never());
            components.verify(() -> ItemComponents.writtenBook(first), never());
            components.verify(() -> ItemComponents.writtenBook(hidden), never());
            components.verify(() -> ItemComponents.draft(any()), never());
            verifyNoInteractions(hidden, first, second);
            verify(signed, times(2)).title();
            verifyNoMoreInteractions(signed);
            verify(top, times(2)).effectiveName();
            verifyNoMoreInteractions(top);
        }
    }

    @Test
    void fullyFilteredTitlesCannotFallBackToTheUnfilteredName() {
        var signed = mock(WrittenBookContent.class);
        when(signed.title()).thenReturn(Filtered.of("Private", ""));
        when(reader.getClientOption(ClientOption.TEXT_FILTERING_ENABLED)).thenReturn(true);
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
            components.when(() -> ItemComponents.writtenBook(top)).thenReturn(signed);
            assertNull(BookReading.index(reader, List.of(hidden, hidden)));
            var index = BookReading.index(reader, List.of(hidden, top));
            assertEquals(Component.translatable("item.minecraft.written_book"), index.children().getLast());
            verifyNoInteractions(top, hidden);
        }
    }

    @Test
    void onlyAnEnabledVisiblePileCanShowThePrivateIndexToANonSpectator() {
        var labels = mock(ActivityLabels.class);
        var placed = mock(PlacedItems.class);
        var group = mock(PlacedStack.class);
        var box = mock(Interaction.class);
        var paper = mock(ItemStack.class);
        var world = mock(World.class);
        var point = new Location(world, 2, 68, 4);
        when(reader.getEyeLocation()).thenReturn(point);
        when(box.getLocation()).thenAnswer(call -> point.clone());
        when(placed.displayAt(box)).thenReturn(group);
        when(paper.getType()).thenReturn(Material.PAPER);
        when(reader.getGameMode()).thenReturn(GameMode.SPECTATOR, GameMode.SURVIVAL);
        when(group.canEdit(Material.FEATHER)).thenReturn(false, true);
        when(group.items()).thenReturn(List.of(first, top));
        when(first.effectiveName()).thenReturn(Component.text("Book"));
        when(top.effectiveName()).thenReturn(Component.text("Notes"));
        var config = new YamlConfiguration();
        config.set("book-pile-index", true);
        var tool = new DisplayInspection(placed, labels, config);
        try (var sight = mockStatic(Sightline.class); var components = mockStatic(ItemComponents.class)) {
            var hit = new RayTraceResult(point.toVector(), box);
            sight.when(() -> Sightline.trace(reader, point, 6, Interaction.class)).thenReturn(null, hit);
            tool.inspect(reader, paper);
            new DisplayInspection(placed, labels, new YamlConfiguration()).inspect(reader, paper);
            tool.inspect(reader, paper);
            tool.inspect(reader, paper);
            verify(group, never()).items();
            verifyNoInteractions(labels, top, first);
            components.verifyNoInteractions();
            tool.inspect(reader, paper);
            verify(labels).showPrivateText(eq(reader), eq(point.clone().add(0, 1, 0)), any(), eq(100));
            verify(group).items();
            verify(group, never()).cycleBooks(anyBoolean());
            verify(reader, never()).getInventory();
            verify(reader, never()).openBook(any(ItemStack.class));
            verify(paper, never()).setAmount(anyInt());
        }
    }
}
