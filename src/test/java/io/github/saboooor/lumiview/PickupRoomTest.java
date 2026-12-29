package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.destroystokyo.paper.ClientOption;
import io.papermc.paper.datacomponent.item.WritableBookContent;
import io.papermc.paper.text.Filtered;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

class PickupRoomTest extends ItemComponentFixture {
    private final DroppedItemLabels labels = new DroppedItemLabels(mock(PacketHolograms.Sender.class));
    private final SneakInspections tool = new SneakInspections(List.of(labels));
    private final Player player = mock(Player.class);
    private final World world = mock(World.class);
    private final Item drop = mock(Item.class);
    private final ItemStack stack = mock(ItemStack.class);
    private final ItemStack held = mock(ItemStack.class);
    private final ItemStack other = mock(ItemStack.class);
    private final ItemStack partial = mock(ItemStack.class);
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final PlayerToggleSneakEvent sneak = new PlayerToggleSneakEvent(player, true);

    @BeforeEach
    void setup() {
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getInventory()).thenReturn(inventory);
        when(player.getCanPickupItems()).thenReturn(true);
        when(inventory.getItemInMainHand()).thenReturn(held);
        when(held.getType()).thenReturn(Material.HOPPER);
        when(inventory.getItemInOffHand()).thenReturn(other);
        when(other.isEmpty()).thenReturn(true);
        when(partial.getAmount()).thenReturn(57);
        when(held.getAmount()).thenReturn(1);
        when(inventory.getMaxStackSize()).thenReturn(99);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{held, partial});
        when(stack.getAmount()).thenReturn(32);
        when(stack.getType()).thenReturn(Material.STONE);
        when(stack.isSimilar(partial)).thenReturn(true);
        when(stack.getMaxStackSize()).thenReturn(64);
        when(drop.getUniqueId()).thenReturn(UUID.randomUUID());
        when(drop.isEmpty()).thenReturn(true);
        when(drop.isValid()).thenReturn(true);
        when(drop.canPlayerPickup()).thenReturn(true);
        when(drop.isTrackedBy(player)).thenReturn(true);
        when(drop.getItemStack()).thenReturn(stack);
        when(player.canSee(drop)).thenReturn(true);
        when(player.isChunkSent(0L)).thenReturn(true);
        when(player.getEyeLocation()).thenReturn(new Location(world, 2, 64, 3));
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.rayTrace(any(), any(), eq(6d), eq(FluidCollisionMode.NEVER), eq(false), eq(0d), any()))
                .thenAnswer(call -> {
                    Predicate<Entity> filter = call.getArgument(6);
                    return filter.test(drop) ? new RayTraceResult(new Vector(2, 64, 5), drop) : null;
                });
        labels.track(drop);
    }

    @AfterEach
    void reset() { HologramGroup.clear(); }

    @Test
    void exactPartialPickupsIncludeOnlyAnExistingOffhandStackAndRespectPickupDelays() {
        when(drop.getPickupDelay()).thenReturn(21, 0, -1, 0);
        UUID owner = player.getUniqueId();
        when(drop.getOwner()).thenReturn(owner);
        tool.onSneak(sneak);
        when(other.isEmpty()).thenReturn(false);
        when(other.getAmount()).thenReturn(52);
        when(stack.isSimilar(other)).thenReturn(true);
        tool.onSneak(sneak);
        when(stack.isSimilar(partial)).thenReturn(false);
        when(stack.isSimilar(other)).thenReturn(false);
        tool.onSneak(sneak);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{held, partial, null});
        tool.onSneak(sneak);
        var lines = ArgumentCaptor.forClass(Component.class);
        verify(player, times(4)).sendActionBar(lines.capture());
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals(List.of("Space for 7/32 · 25 won't fit · Wait 2s", "Space for 19/32 · 13 won't fit",
                "Space for 0/32 · 32 won't fit", "Space for 32/32"), lines.getAllValues().stream().map(plain::serialize).toList());
        verify(stack, never()).setAmount(anyInt());
        verify(drop, never()).remove();
        verify(inventory, never()).getArmorContents();
        assertFalse(sneak.isCancelled());
    }

    @Test
    void bundleAndBoxRoomStaySeparateFromPickupAndRespectTheirOwnLimits() {
        when(other.isEmpty()).thenReturn(false);
        when(other.getAmount()).thenReturn(1);
        when(other.getType()).thenReturn(Material.RED_BUNDLE);
        when(partial.getMaxStackSize()).thenReturn(64);
        components.when(() -> ItemComponents.packedContents(other)).thenReturn(List.of(partial));
        tool.onSneak(sneak);
        when(other.getType()).thenReturn(Material.GREEN_SHULKER_BOX);
        tool.onSneak(sneak);
        var lines = ArgumentCaptor.forClass(Component.class);
        verify(player, times(2)).sendActionBar(lines.capture());
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals(List.of("Space for 7/32 · 25 won't fit · Bundle fits 7/32",
                        "Space for 7/32 · 25 won't fit · Box fits 32/32"),
                lines.getAllValues().stream().map(plain::serialize).toList());
        verify(other, never()).setAmount(anyInt());
        verify(partial, never()).setAmount(anyInt());
        verify(drop, never()).remove();
    }

    @ParameterizedTest
    @ValueSource(strings = {"disabled", "hidden", "sealed", "noSpace", "nested", "stacked", "unknownWeight"})
    void unsupportedPackingNeverChangesThePickupReading(String reason) {
        var live = new DroppedItemLabels(mock(PacketHolograms.Sender.class), -1, !reason.equals("disabled"));
        live.track(drop);
        when(other.isEmpty()).thenReturn(false);
        when(other.getAmount()).thenReturn(reason.equals("stacked") ? 2 : 1);
        when(other.getType()).thenReturn(Material.BUNDLE);
        when(partial.getMaxStackSize()).thenReturn(reason.equals("noSpace") ? 57 : 64);
        if (reason.equals("nested")) when(stack.getType()).thenReturn(Material.BUNDLE);
        components.when(() -> ItemComponents.packedContents(other)).thenReturn(reason.equals("sealed") ? null : List.of(partial));
        components.when(() -> ItemComponents.hidesName(partial)).thenReturn(reason.equals("hidden"));
        components.when(() -> ItemComponents.specialBundleWeight(stack)).thenReturn(reason.equals("unknownWeight"));
        live.inspect(player, held);
        var text = ArgumentCaptor.forClass(Component.class);
        verify(player).sendActionBar(text.capture());
        assertEquals("Space for 7/32 · 25 won't fit", PlainTextComponentSerializer.plainText().serialize(text.getValue()));
        if (List.of("disabled", "stacked", "nested").contains(reason)) {
            components.verify(() -> ItemComponents.packedContents(any()), never());
        }
    }

    @Test
    void offhandChestRanksCarriedBoxesForTheDropInPrivateChat() {
        when(other.isEmpty()).thenReturn(false);
        when(other.getType()).thenReturn(Material.CHEST);
        when(player.hasPermission("lumiview.toggle")).thenReturn(true);
        var bundle = mock(ItemStack.class);
        when(bundle.getType()).thenReturn(Material.BUNDLE);
        when(bundle.getAmount()).thenReturn(1);
        when(partial.getType()).thenReturn(Material.STONE);
        when(partial.getMaxStackSize()).thenReturn(64);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{held, partial, bundle});
        components.when(() -> ItemComponents.packedContents(bundle)).thenReturn(List.of(partial));
        components.when(() -> ItemComponents.customName(bundle)).thenReturn(Component.text("Travel"));
        tool.onSneak(sneak);
        var message = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(message.capture());
        assertEquals("Room for 7 · Drop 32 · Left over 25\nHotbar 3 · Travel · Room 7",
                PlainTextComponentSerializer.plainText().serialize(message.getValue()));
        verify(player).sendActionBar(any(Component.class));
        verify(inventory).getStorageContents();
        verify(inventory).getItemInOffHand();
        verify(inventory, never()).setItem(anyInt(), any());
    }

    @Test
    void hiddenChestRestrictedSearchAndContainerDropsOnlyShowTheOrdinaryReading() {
        when(other.isEmpty()).thenReturn(false);
        when(other.getType()).thenReturn(Material.CHEST);
        tool.onSneak(sneak);
        when(player.hasPermission("lumiview.toggle")).thenReturn(true);
        components.when(() -> ItemComponents.hidesName(other)).thenReturn(true);
        tool.onSneak(sneak);
        components.when(() -> ItemComponents.hidesName(other)).thenReturn(false);
        when(stack.getType()).thenReturn(Material.BLUE_SHULKER_BOX);
        tool.onSneak(sneak);
        when(stack.getType()).thenReturn(Material.STONE);
        var disabled = new DroppedItemLabels(mock(PacketHolograms.Sender.class), -1, false);
        disabled.track(drop);
        disabled.inspect(player, held);
        verify(player, times(4)).sendActionBar(any(Component.class));
        verify(player, never()).sendMessage(any(Component.class));
    }

    @Test
    void pageOneGoalsUseOnlyTheReadableQuantityAndOnlyCountWhatCanFit() {
        when(other.isEmpty()).thenReturn(false);
        when(other.getType()).thenReturn(Material.WRITABLE_BOOK);
        when(partial.getType()).thenReturn(Material.STONE);
        var book = mock(WritableBookContent.class);
        components.when(() -> ItemComponents.draft(other)).thenReturn(book);
        when(book.pages()).thenReturn(List.of(Filtered.of("?900x =stone", "?80x =stone")));
        when(player.getClientOption(ClientOption.TEXT_FILTERING_ENABLED)).thenReturn(true);
        tool.onSneak(sneak);
        when(stack.isSimilar(partial)).thenReturn(false);
        tool.onSneak(sneak);
        components.when(() -> ItemComponents.hidesName(partial)).thenReturn(true);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{partial, null});
        tool.onSneak(sneak);
        var lines = ArgumentCaptor.forClass(Component.class);
        verify(player, times(3)).sendActionBar(lines.capture());
        verify(inventory, times(3)).getStorageContents();
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals(List.of("Space for 7/32 · 25 won't fit · Goal 57 → 64/80",
                        "Space for 0/32 · 32 won't fit · Goal 57 → 57/80", "Space for 32/32 · Goal 0 → 32/80"),
                lines.getAllValues().stream().map(plain::serialize).toList());
        verify(other, never()).setItemMeta(any());
    }

    @Test
    void aGoalForWritableBooksDoesNotCountItselfAndIgnoresUnrelatedOrLaterTerms() {
        when(other.isEmpty()).thenReturn(false);
        when(other.getType()).thenReturn(Material.WRITABLE_BOOK);
        when(other.getAmount()).thenReturn(1);
        var book = mock(WritableBookContent.class);
        components.when(() -> ItemComponents.draft(other)).thenReturn(book);
        when(book.pages()).thenReturn(List.of(Filtered.of("?1x =writable_book\n?stone\n?4x =stone_slab\n+page", null),
                Filtered.of("?4x =stone", null)));
        assertNull(DroppedItemLabels.goalHint(player, stack, new ItemStack[]{held}, other, 2));
        when(stack.getType()).thenReturn(Material.WRITABLE_BOOK);
        assertEquals(Component.text(" · Goal 0 → 1/1", NamedTextColor.GREEN),
                DroppedItemLabels.goalHint(player, stack, new ItemStack[]{held}, other, 1));
        components.when(() -> ItemComponents.hidesName(other)).thenReturn(true);
        assertNull(DroppedItemLabels.goalHint(player, stack, new ItemStack[]{held}, other, 1));
    }

    @Test
    void customLimitsAndAnOversizeStackDoNotInventSpace() {
        when(stack.getMaxStackSize()).thenReturn(16);
        when(partial.getAmount()).thenReturn(13);
        var slots = new ItemStack[]{partial, null, other};
        assertEquals(32, PackingSpace.pickup(stack, slots, other, 99));
        assertEquals(24, PackingSpace.pickup(stack, slots, other, 12));
        when(stack.getMaxStackSize()).thenReturn(1);
        assertEquals(2, PackingSpace.pickup(stack, slots, other, 12));
    }

    @ParameterizedTest
    @ValueSource(strings = {"owner", "noPlayer", "drop"})
    void blockedPickupsRevealNeitherOwnershipNorStorage(String reason) {
        switch (reason) {
            case "owner" -> when(drop.getOwner()).thenReturn(UUID.randomUUID());
            case "noPlayer" -> when(player.getCanPickupItems()).thenReturn(false);
            case "drop" -> when(drop.canPlayerPickup()).thenReturn(false);
        }
        tool.onSneak(sneak);
        verify(player).sendActionBar(Component.text("Pickup unavailable", NamedTextColor.GRAY));
        verify(inventory, never()).getStorageContents();
    }

    @ParameterizedTest
    @ValueSource(strings = {"other", "unseen", "invalid", "concealed", "invisible", "unsent", "rider", "stale",
            "untargeted", "tool", "drops", "activity", "spectator"})
    void onlyLiveVisibleDropsAndViewersCanBeChecked(String reason) {
        switch (reason) {
            case "other" -> when(held.getType()).thenReturn(Material.DROPPER);
            case "unseen" -> when(player.canSee(drop)).thenReturn(false);
            case "invalid" -> when(drop.isValid()).thenReturn(false);
            case "concealed" -> components.when(() -> ItemComponents.hidesName(stack)).thenReturn(true);
            case "invisible" -> when(drop.isInvisible()).thenReturn(true);
            case "unsent" -> when(player.isChunkSent(0L)).thenReturn(false);
            case "rider" -> when(drop.isEmpty()).thenReturn(false);
            case "stale" -> when(drop.getUniqueId()).thenReturn(UUID.randomUUID());
            case "untargeted" -> when(drop.isTrackedBy(player)).thenReturn(false);
            case "tool" -> components.when(() -> ItemComponents.hidesName(held)).thenReturn(true);
            case "drops" -> HologramGroup.DROPS.setHidden(player, true);
            case "activity" -> HologramGroup.ACTIVITY.setHidden(player, true);
            case "spectator" -> when(player.getGameMode()).thenReturn(GameMode.SPECTATOR);
        }
        tool.onSneak(sneak);
        verify(player, never()).sendActionBar(any(Component.class));
        verify(inventory, never()).getStorageContents();
        verify(drop, never()).getOwner();
    }
}
