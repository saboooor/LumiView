package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.destroystokyo.paper.ClientOption;
import io.papermc.paper.datacomponent.item.ItemEnchantments;
import io.papermc.paper.datacomponent.item.WritableBookContent;
import io.papermc.paper.text.Filtered;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.MockitoAnnotations;
import org.mockito.Spy;

class ItemPresentationsTest extends ItemComponentFixture {
    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
    @Spy private final HoverLabels labels = new HoverLabels(null, null, sender);
    @Mock private SpyglassPins markers;
    @Mock private ActivityLabels activity;
    @Mock private MobLabels animals;
    @Mock private ShelfUpdates shelves;
    @InjectMocks private final LumiViewPlugin plugin = mock(LumiViewPlugin.class);
    private final YamlConfiguration config = new YamlConfiguration();
    private final Command command = mock(Command.class);
    private final Player owner = mock(Player.class);
    private final Player viewer = mock(Player.class);
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final ItemStack held = mock(ItemStack.class);
    private final ItemStack copy = mock(ItemStack.class);
    private final World world = mock(World.class);
    private final UUID id = UUID.randomUUID();
    private MockedStatic<Bukkit> bukkit;
    private AutoCloseable mocks;

    @BeforeEach
    void setup() {
        mocks = MockitoAnnotations.openMocks(this);
        when(plugin.getConfig()).thenReturn(config);
        doCallRealMethod().when(plugin).onCommand(any(), any(), anyString(), any());
        when(command.getName()).thenReturn("lumiview");
        when(owner.getUniqueId()).thenReturn(id);
        when(owner.getInventory()).thenReturn(inventory);
        when(inventory.getItemInMainHand()).thenReturn(held);
        when(held.clone()).thenReturn(copy);
        when(held.getAmount()).thenReturn(3);
        when(copy.getAmount()).thenReturn(3);
        when(copy.isSimilar(held)).thenReturn(true);
        when(copy.isSimilar(copy)).thenReturn(true);
        when(copy.clone()).thenReturn(copy);
        when(copy.computeTooltipLines(any(), same(viewer))).thenReturn(List.of(Component.text("Gift")));
        when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
        when(viewer.getEyeLocation()).thenAnswer(call -> new Location(world, 4, 65, 3));
        when(viewer.isSneaking()).thenReturn(true);
        when(viewer.isChunkSent(0L)).thenReturn(true);
        when(viewer.canSee((Entity) owner)).thenReturn(true);
        when(owner.canSee(viewer)).thenReturn(true);
        when(owner.isTrackedBy(viewer)).thenReturn(true);
        when(owner.getLocation()).thenAnswer(call -> new Location(world, 4, 64, 6));
        when(owner.getHeight()).thenReturn(1.8);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.rayTraceEntities(any(), any(), eq(5.0), eq(0.0), any())).thenAnswer(call -> {
            Predicate<Entity> filter = call.getArgument(4);
            assertFalse(filter.test(viewer));
            return filter.test(owner) ? new RayTraceResult(new Vector(4, 65, 6), owner) : null;
        });
        when(sender.nextEntityId()).thenReturn(55);
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(owner);
        bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(viewer));
    }

    @AfterEach
    void reset() throws Exception {
        bukkit.close();
        mocks.close();
        HologramGroup.clear();
    }

    private void present() {
        assertTrue(plugin.onCommand(owner, command, "lv", new String[]{"PRESENT"}));
    }

    private void aimAtOwner() {
        when(world.rayTrace(any(), any(), eq(5d), any(), eq(false), eq(0d), any())).thenAnswer(call -> {
            Predicate<Entity> filter = call.getArgument(6);
            return filter.test(owner) ? new RayTraceResult(new Vector(4, 65, 6), owner) : null;
        });
        when(copy.getType()).thenReturn(Material.OAK_LOG);
        doCallRealMethod().when(plugin).requestedSupply(viewer);
    }

    private void faceEachOther() {
        aimAtOwner();
        when(owner.getEyeLocation()).thenAnswer(call -> new Location(world, 4, 65, 6, 180, 0));
        when(owner.isChunkSent(0L)).thenReturn(true);
        when(owner.canSee((Entity) viewer)).thenReturn(true);
        when(viewer.canSee(owner)).thenReturn(true);
        when(viewer.isTrackedBy(owner)).thenReturn(true);
        when(viewer.getWorld()).thenReturn(world);
        when(owner.getWorld()).thenReturn(world);
        when(world.rayTrace(any(), any(), eq(5d), any(), eq(false), eq(0d), any())).thenAnswer(call -> {
            Location eye = call.getArgument(0);
            Predicate<Entity> filter = call.getArgument(6);
            boolean fromOwner = eye.getZ() == 6;
            Player target = fromOwner ? viewer : owner;
            return filter.test(target) ? new RayTraceResult(new Vector(4, 65, fromOwner ? 3 : 6), target) : null;
        });
        UUID helper = viewer.getUniqueId();
        bukkit.when(() -> Bukkit.getPlayer(helper)).thenReturn(viewer);
    }

    @Test
    void twoGearChoicesRevealOnlyTheDifferencesToTheParticipantsAndThenExpire() {
        var other = gear();
        compare(owner);
        assertNull(labels.presentations.offer(owner, viewer));
        assertNull(labels.presentations.request(viewer));
        verify(viewer, never()).sendMessage(any(Component.class));
        assertTrue(plugin.onCommand(owner, command, "lv", new String[]{"present", "status"}));
        var plain = PlainTextComponentSerializer.plainText();
        verify(owner).sendMessage(argThat((Component text) -> plain.serialize(text).startsWith("Comparing · 20s left")));
        clearInvocations(owner, viewer);
        compare(viewer);
        var result = ArgumentCaptor.forClass(Component.class);
        verify(owner).sendMessage(result.capture());
        String mine = plain.serialize(result.getValue());
        assertTrue(mine.contains("Yours · item.minecraft.iron_pickaxe · 128/250"));
        assertTrue(mine.contains("Theirs · item.minecraft.diamond_pickaxe · 1411/1561"));
        assertTrue(mine.endsWith("No enchantments"));
        verify(viewer).sendMessage(result.capture());
        String theirs = plain.serialize(result.getValue());
        assertTrue(theirs.contains("Yours · item.minecraft.diamond_pickaxe · 1411/1561"));
        assertTrue(theirs.contains("Theirs · item.minecraft.iron_pickaxe · 128/250"));
        for (var person : List.of(owner, viewer)) {
            assertTrue(plugin.onCommand(person, command, "lv", new String[]{"present", "status"}));
            verify(person).sendMessage(Component.text("No active item presentation.", NamedTextColor.GRAY));
        }
        verify(other, never()).setAmount(anyInt());
        verify(inventory, never()).getStorageContents();
        verify(viewer.getInventory(), never()).getStorageContents();
        components.verify(() -> ItemComponents.customName(any()), never());
    }

    @Test
    void enchantmentNamesKeepOnlyTheirTranslationOrAPlainCaption() {
        var name = Component.translatable("enchantment.minecraft.efficiency")
                .append(Component.text("SECRET")).clickEvent(ClickEvent.runCommand("/SECRET"));
        assertEquals(Component.translatable("enchantment.minecraft.efficiency", NamedTextColor.LIGHT_PURPLE),
                NoteItems.effectName(name, false));
        assertEquals(Component.text("Digging", NamedTextColor.LIGHT_PURPLE),
                NoteItems.effectName(Component.text("Digging").clickEvent(ClickEvent.runCommand("/SECRET")), false));
    }

    private void compare(Player player) {
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"present", "CoMpArE"}));
    }

    private ItemStack gear() {
        faceEachOther();
        var iron = mock(Material.class);
        var diamond = mock(Material.class);
        when(iron.translationKey()).thenReturn("item.minecraft.iron_pickaxe");
        when(diamond.translationKey()).thenReturn("item.minecraft.diamond_pickaxe");
        var other = mock(ItemStack.class);
        var otherCopy = mock(ItemStack.class);
        var bag = mock(PlayerInventory.class);
        when(viewer.getInventory()).thenReturn(bag);
        when(bag.getItemInMainHand()).thenReturn(other);
        when(held.getType()).thenReturn(iron);
        when(copy.getType()).thenReturn(iron);
        when(other.getType()).thenReturn(diamond);
        when(other.clone()).thenReturn(otherCopy);
        when(otherCopy.getType()).thenReturn(diamond);
        when(otherCopy.isSimilar(other)).thenReturn(true);
        for (var piece : List.of(held, copy, other, otherCopy)) when(piece.getAmount()).thenReturn(1);
        var first = mock(ItemEnchantments.class);
        var second = mock(ItemEnchantments.class);
        when(first.enchantments()).thenReturn(Map.of());
        when(second.enchantments()).thenReturn(Map.of());
        components.when(() -> ItemComponents.visibleEnchantments(held)).thenReturn(first);
        components.when(() -> ItemComponents.visibleEnchantments(other)).thenReturn(second);
        components.when(() -> ItemComponents.toolWear(held)).thenReturn(new ItemComponents.Wear(122, 250));
        components.when(() -> ItemComponents.toolWear(other)).thenReturn(new ItemComponents.Wear(150, 1561));
        return other;
    }

    @ParameterizedTest
    @ValueSource(strings = {"late", "slot", "changed", "stop", "normal", "private", "hidden", "blocked", "optedOut", "different"})
    void oneChoiceOrStalePermissionCannotDiscloseGear(String reason) {
        var other = gear();
        if (reason.equals("normal")) present();
        else if (reason.equals("private")) plugin.onCommand(owner, command, "lv", new String[]{"present", "private"});
        else compare(owner);
        clearInvocations(owner, viewer);
        switch (reason) {
            case "late" -> {
                for (int i = 0; i < 400; i += HoverLabels.PERIOD) labels.presentations.refresh();
            }
            case "slot" -> when(inventory.getHeldItemSlot()).thenReturn(1);
            case "changed" -> when(copy.isSimilar(held)).thenReturn(false);
            case "stop" -> labels.presentations.stop(owner);
            case "hidden" -> components.when(() -> ItemComponents.visibleEnchantments(other)).thenReturn(null);
            case "blocked" -> when(owner.canSee(viewer)).thenReturn(false);
            case "optedOut" -> HologramGroup.HOVER.setHidden(owner, true);
            case "different" -> when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
        }
        compare(viewer);
        verify(owner, never()).sendMessage(any(Component.class));
        var message = ArgumentCaptor.forClass(Component.class);
        verify(viewer).sendMessage(message.capture());
        assertFalse(PlainTextComponentSerializer.plainText().serialize(message.getValue()).contains("Yours"));
        assertFalse(message.getValue().toString().contains("iron_pickaxe"));
    }

    @Test
    void privateTooltipGoesOnlyToTheChosenViewerAndOnlyWhenTheyInspectIt() {
        faceEachOther();
        var bystander = mock(Player.class);
        when(bystander.getUniqueId()).thenReturn(UUID.randomUUID());
        when(owner.canSee(bystander)).thenReturn(true);
        present();
        assertNotNull(labels.presentations.offer(owner, bystander));
        assertTrue(plugin.onCommand(owner, command, "lv", new String[]{"present", "PRIVATE"}));
        assertNull(labels.presentations.offer(owner, bystander));
        when(viewer.isSneaking()).thenReturn(false, true);
        labels.refresh();
        verifyNoInteractions(sender);
        labels.refresh();
        verify(sender).spawnText(same(viewer), eq(55), any(), any(),
                eq(Component.empty().append(Component.text("Gift"))), anyInt(), anyFloat(), anyFloat(), any());
        verify(viewer, never()).sendMessage(any(Component.class));
        verify(viewer, never()).getInventory();
        verify(copy, never()).computeTooltipLines(any(), same(bystander));
        present();
        assertNotNull(labels.presentations.offer(owner, bystander));
    }

    private ItemStack askForLogs(String... args) {
        faceEachOther();
        var bag = mock(PlayerInventory.class);
        var sample = stack(Material.OAK_LOG, 1);
        var snapshot = stack(Material.OAK_LOG, 1);
        when(viewer.getInventory()).thenReturn(bag);
        when(bag.getItemInMainHand()).thenReturn(sample);
        when(sample.clone()).thenReturn(snapshot);
        when(snapshot.isSimilar(sample)).thenReturn(true);
        when(held.getType()).thenReturn(Material.OAK_LOG);
        assertTrue(plugin.onCommand(viewer, command, "lv", args));
        return sample;
    }

    @Test
    void offeringAStackRepliesToJustOneRequestAndUsesItsRemainingTime() {
        askForLogs("present", "private", "13");
        for (int i = 0; i < 170; i++) labels.presentations.refresh();
        assertTrue(plugin.onCommand(owner, command, "lv", new String[]{"present", "OFFER"}));
        var reply = labels.presentations.offer(owner, viewer);
        assertNotNull(reply);
        assertSame(copy, reply.sample());
        assertEquals(400, reply.until());
        var guest = mock(Player.class);
        when(guest.getUniqueId()).thenReturn(UUID.randomUUID());
        when(owner.canSee(guest)).thenReturn(true);
        assertNull(labels.presentations.offer(owner, guest));
        assertNull(labels.presentations.request(viewer));
        for (int i = 0; i < 29; i++) labels.refresh();
        verify(sender).spawnText(same(viewer), eq(55), any(), any(),
                eq(Component.empty().append(Component.text("Gift")).appendNewline()
                        .append(Component.text("Offered 3 · Requested 13", NamedTextColor.YELLOW))),
                anyInt(), anyFloat(), anyFloat(), any());
        verify(viewer).sendMessage(any(Component.class));
        verify(inventory, never()).getStorageContents();
        verify(viewer.getInventory(), never()).getStorageContents();
        verify(held, never()).setAmount(anyInt());
        labels.refresh();
        verify(sender).destroy(viewer, 55);
        assertNull(labels.presentations.offer(owner, viewer));
    }

    @Test
    void offeringAnAlreadyPresentedStackReplacesTheCaptionWithoutMovingItems() {
        askForLogs("present", "3");
        plugin.onCommand(owner, command, "lv", new String[]{"present", "private"});
        labels.refresh();
        plugin.onCommand(owner, command, "lv", new String[]{"present", "offer"});
        labels.refresh();
        var tooltip = Component.empty().append(Component.text("Gift"));
        verify(sender).updateText(viewer, 55, tooltip.appendNewline()
                .append(Component.text("Offered 3 · Requested 3", NamedTextColor.GREEN)));
        plugin.onCommand(owner, command, "lv", new String[]{"present", "private"});
        labels.refresh();
        verify(sender).updateText(viewer, 55, tooltip);
        verify(sender).nextEntityId();
        verify(held, never()).setAmount(anyInt());
    }

    @ParameterizedTest
    @ValueSource(strings = {"new-request", "stop", "request-stack", "offered-stack", "request-slot", "reply-slot"})
    void repliesCannotOutliveOrAttachToAReplacementRequest(String reason) {
        var sample = askForLogs("present", "5");
        String[] reply = {"present", "offer"};
        plugin.onCommand(owner, command, "lv", reply);
        assertNotNull(labels.presentations.offer(owner, viewer));
        switch (reason) {
            case "new-request" -> plugin.onCommand(viewer, command, "lv", new String[]{"present", "5"});
            case "stop" -> plugin.onCommand(viewer, command, "lv", new String[]{"present", "stop"});
            case "request-stack" -> when(sample.getAmount()).thenReturn(4);
            case "offered-stack" -> when(held.getAmount()).thenReturn(1);
            case "request-slot" -> labels.onSlotChange(new PlayerItemHeldEvent(viewer, 0, 2));
            case "reply-slot" -> labels.onSlotChange(new PlayerItemHeldEvent(owner, 0, 2));
        }
        labels.refresh();
        assertNull(labels.presentations.offer(owner, viewer));
        verifyNoInteractions(sender);
    }

    @ParameterizedTest
    @ValueSource(strings = {"no-request", "expired", "wrong", "hidden", "empty", "spectator", "not-mutual"})
    void repliesNeedALiveVisibleRequestAndAMatchingVisibleStack(String reason) {
        askForLogs("present", "5");
        switch (reason) {
            case "no-request" -> plugin.onCommand(viewer, command, "lv", new String[]{"present"});
            case "expired" -> {
                for (int i = 0; i < 200; i++) labels.presentations.refresh();
            }
            case "wrong" -> when(held.getType()).thenReturn(Material.SPRUCE_LOG);
            case "hidden" -> components.when(() -> ItemComponents.hidesName(held)).thenReturn(true);
            case "empty" -> when(held.isEmpty()).thenReturn(true);
            case "spectator" -> when(owner.getGameMode()).thenReturn(GameMode.SPECTATOR);
            case "not-mutual" -> when(viewer.canSee(owner)).thenReturn(false);
        }
        plugin.onCommand(owner, command, "lv", new String[]{"present", "offer"});
        assertNull(labels.presentations.offer(owner, viewer));
        verify(held, never()).clone();
        verify(inventory, never()).getStorageContents();
    }

    @Test
    void aHelperCanTakeAQuantityNoteWithoutReadingEitherBookOrSendingTheirCountToAnyone() {
        faceEachOther();
        var type = mock(Material.class);
        when(type.name()).thenReturn("OAK_LOG");
        when(type.translationKey()).thenReturn("block.minecraft.oak_log");
        when(copy.getType()).thenReturn(type);
        var bag = mock(PlayerInventory.class);
        var book = mock(ItemStack.class);
        var empty = mock(ItemStack.class);
        var logs = mock(ItemStack.class);
        var hidden = mock(ItemStack.class);
        when(viewer.getInventory()).thenReturn(bag);
        when(book.getType()).thenReturn(Material.WRITABLE_BOOK);
        when(bag.getItemInOffHand()).thenReturn(empty);
        when(empty.isEmpty()).thenReturn(true);
        when(bag.getStorageContents()).thenReturn(new ItemStack[]{book, logs, hidden});
        when(logs.getType()).thenReturn(type);
        when(hidden.getType()).thenReturn(type);
        when(logs.getAmount()).thenReturn(12, 64);
        components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
        plugin.onCommand(owner, command, "lv", new String[]{"present", "private", "64"});
        labels.presentations.inspect(viewer, book);
        labels.presentations.inspect(viewer, book);
        var notes = org.mockito.ArgumentCaptor.forClass(Component.class);
        verify(viewer, times(2)).sendMessage(notes.capture());
        var plain = PlainTextComponentSerializer.plainText();
        var first = notes.getAllValues().getFirst();
        assertEquals("Supply note · 64 × block.minecraft.oak_log\nLoose 12 · Need 52 [Copy goal] [Copy missing]",
                plain.serialize(first));
        assertEquals(List.of(ClickEvent.copyToClipboard("?64x =oak_log"), ClickEvent.copyToClipboard("?52x =oak_log")),
                first.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList());
        assertEquals("Supply note · 64 × block.minecraft.oak_log\nLoose 64 · Ready [Copy goal]", plain.serialize(notes.getValue()));
        verify(owner).sendMessage(any(Component.class));
        verify(inventory, never()).getStorageContents();
        verify(hidden, never()).getAmount();
        verify(book, never()).getItemMeta();
        components.verify(() -> ItemComponents.draft(any()), never());
    }

    @ParameterizedTest
    @ValueSource(strings = {"plain", "expired", "slot", "wall", "private", "hidden", "offhand", "visibility", "untracked"})
    void aNoteNeedsAFreshAuthorizedRequestAndAnEmptyOffhand(String reason) {
        faceEachOther();
        var bag = mock(PlayerInventory.class);
        var book = mock(ItemStack.class);
        var other = mock(ItemStack.class);
        when(viewer.getInventory()).thenReturn(bag);
        when(book.getType()).thenReturn(Material.WRITABLE_BOOK);
        when(bag.getItemInOffHand()).thenReturn(other);
        when(other.isEmpty()).thenReturn(!reason.equals("offhand"));
        if (reason.equals("plain")) present();
        else plugin.onCommand(owner, command, "lv", new String[]{"present", "private", "64"});
        switch (reason) {
            case "expired" -> {
                for (int i = 0; i < 400; i += HoverLabels.PERIOD) labels.presentations.refresh();
            }
            case "slot" -> when(inventory.getHeldItemSlot()).thenReturn(1);
            case "wall" -> doReturn(null).when(world).rayTrace(any(), any(), anyDouble(), any(), anyBoolean(), anyDouble(), any());
            case "private" -> when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
            case "hidden" -> components.when(() -> ItemComponents.hidesName(book)).thenReturn(true);
            case "visibility" -> HologramGroup.HOVER.setHidden(viewer, true);
            case "untracked" -> when(viewer.isTrackedBy(owner)).thenReturn(false);
        }
        labels.presentations.inspect(viewer, book);
        verify(viewer, never()).sendMessage(any(Component.class));
        verify(bag, never()).getStorageContents();
    }

    @Test
    void privateRequestCannotBeUsedByOtherPlayersToSearchForSupplies() {
        faceEachOther();
        var bystander = mock(Player.class);
        when(bystander.getUniqueId()).thenReturn(UUID.randomUUID());
        when(bystander.getEyeLocation()).thenAnswer(call -> new Location(world, 4, 65, 3));
        when(bystander.isChunkSent(0L)).thenReturn(true);
        when(bystander.canSee((Entity) owner)).thenReturn(true);
        when(owner.isTrackedBy(bystander)).thenReturn(true);
        when(owner.canSee(bystander)).thenReturn(true);
        var wood = mock(Material.class);
        when(wood.translationKey()).thenReturn("block.minecraft.oak_log");
        when(wood.isItem()).thenReturn(true);
        when(held.isEmpty()).thenReturn(true);
        try (var types = mockStatic(Material.class, CALLS_REAL_METHODS)) {
            types.when(() -> Material.getMaterial("OAK_LOG")).thenReturn(wood);
            plugin.onCommand(owner, command, "lv", new String[]{"present", "private", "64", "oak", "log"});
        }
        assertEquals(new ItemPresentations.Request(ShelfSearch.request(wood), 64), labels.presentations.request(viewer));
        assertNull(labels.presentations.request(bystander));
        assertNull(labels.presentations.offer(owner, bystander));
        plugin.onCommand(owner, command, "lv", new String[]{"present", "status"});
        verify(owner).sendMessage(argThat((Component text) -> PlainTextComponentSerializer.plainText()
                .serialize(text).startsWith("Private · 20s left")));
        verify(bystander, never()).getInventory();
        verify(viewer, never()).getInventory();
        verify(held, never()).clone();
        when(viewer.isInvisible()).thenReturn(true);
        assertNull(labels.presentations.request(viewer));
        when(viewer.isInvisible()).thenReturn(false);
        assertNull(labels.presentations.request(viewer));
    }

    @ParameterizedTest
    @ValueSource(strings = {"wall", "hidden", "untracked", "invisible", "spectator", "dead", "hover", "syntax"})
    void aFailedPrivatePresentationNeverLeavesAPublicOfferRunning(String reason) {
        faceEachOther();
        present();
        switch (reason) {
            case "wall" -> when(world.rayTrace(any(), any(), eq(5d), any(), eq(false), eq(0d), any()))
                    .thenReturn(new RayTraceResult(new Vector(4, 65, 4)));
            case "hidden" -> when(viewer.canSee(owner)).thenReturn(false);
            case "untracked" -> when(owner.isTrackedBy(viewer)).thenReturn(false);
            case "invisible" -> when(viewer.isInvisible()).thenReturn(true);
            case "spectator" -> when(viewer.getGameMode()).thenReturn(GameMode.SPECTATOR);
            case "dead" -> when(viewer.isDead()).thenReturn(true);
            case "hover" -> HologramGroup.HOVER.setHidden(viewer, true);
        }
        String arg = reason.equals("syntax") ? "list" : "64";
        assertTrue(plugin.onCommand(owner, command, "lv", new String[]{"present", "private", arg}));
        assertNull(labels.presentations.offer(owner, viewer));
        verify(held).clone();
        verify(viewer, never()).sendMessage(any(Component.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"hidden", "untracked", "invisible", "spectator", "world", "quit", "dead", "hover", "slot"})
    void privateSharingEndsOnLossOfAccessButHelpersCanStillSwitchSlots(String reason) {
        faceEachOther();
        assertTrue(plugin.onCommand(owner, command, "lv", new String[]{"present", "private", "13"}));
        assertEquals(new ItemPresentations.Request(ShelfSearch.request(Material.OAK_LOG), 13), labels.presentations.request(viewer));
        switch (reason) {
            case "hidden" -> when(viewer.canSee(owner)).thenReturn(false);
            case "untracked" -> when(viewer.isTrackedBy(owner)).thenReturn(false);
            case "invisible" -> when(viewer.isInvisible()).thenReturn(true);
            case "spectator" -> when(viewer.getGameMode()).thenReturn(GameMode.SPECTATOR);
            case "world" -> labels.changeWorld(new PlayerChangedWorldEvent(viewer, world));
            case "quit" -> {
                var event = mock(PlayerQuitEvent.class);
                when(event.getPlayer()).thenReturn(viewer);
                labels.quit(event);
            }
            case "dead" -> {
                var event = mock(PlayerDeathEvent.class);
                when(event.getEntity()).thenReturn(viewer);
                labels.onDeath(event);
            }
            case "hover" -> {
                when(viewer.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
                plugin.onCommand(viewer, command, "lv", new String[]{"hide", "hover"});
                plugin.onCommand(viewer, command, "lv", new String[]{"show", "hover"});
            }
            case "slot" -> labels.onSlotChange(new PlayerItemHeldEvent(viewer, 0, 1));
        }
        labels.presentations.refresh();
        assertEquals(reason.equals("slot"), labels.presentations.offer(owner, viewer) != null);
        verify(viewer, never()).getInventory();
    }

    @Test
    void locateRequestRequiresBothModulesAndNeverSendsResultsToTheOwner() {
        when(shelves.finderEnabled()).thenReturn(true);
        var result = Component.text("Middle slot");
        when(shelves.locateRequest(viewer)).thenReturn(result);
        String[] args = {"locate", "REQUEST"};
        config.set("item-presentations", false);
        plugin.onCommand(viewer, command, "lv", args);
        verify(shelves, never()).locateRequest(any());
        config.set("item-presentations", true);
        plugin.onCommand(viewer, command, "lv", args);
        verify(viewer).sendMessage(result);
        verify(owner, never()).sendMessage(any(Component.class));
        verify(viewer, never()).getInventory();
    }

    @Test
    void onlyTheHelperSeesLooseAndPackedTotalsAndAccessStopsAsSoonAsTheOfferChanges() {
        aimAtOwner();
        var bag = mock(PlayerInventory.class);
        var empty = stack(Material.AIR, 0);
        var box = stack(Material.BUNDLE, 1);
        var logs = stack(Material.OAK_LOG, 52);
        var hidden = stack(Material.OAK_LOG, 32);
        var unrelated = stack(Material.STRIPPED_OAK_LOG, 64);
        var visible = stack(Material.OAK_LOG, 12);
        when(empty.isEmpty()).thenReturn(true);
        when(viewer.getInventory()).thenReturn(bag);
        when(bag.getItemInMainHand()).thenReturn(empty);
        when(bag.getItemInOffHand()).thenReturn(box);
        when(bag.getStorageContents()).thenReturn(new ItemStack[]{null, visible, hidden, unrelated});
        components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
        components.when(() -> ItemComponents.customName(box)).thenReturn(Component.text("Wood"));
        components.when(() -> ItemComponents.packedContents(box)).thenReturn(List.of(logs, hidden, unrelated));
        String[] packed = {"locate", "packed"};
        present();
        plugin.onCommand(viewer, command, "lv", packed);
        verify(bag, never()).getStorageContents();
        plugin.onCommand(owner, command, "lv", new String[]{"present", "64"});
        clearInvocations(owner);
        var plain = PlainTextComponentSerializer.plainText();
        plugin.onCommand(viewer, command, "lv", packed);
        verify(viewer).sendMessage(argThat((Component message) -> plain.serialize(message)
                .equals("Requested × 64\nLoose 12 · Packed 52 · Ready\nOffhand · Wood × 52")));
        when(logs.getAmount()).thenReturn(30);
        plugin.onCommand(viewer, command, "lv", packed);
        verify(viewer).sendMessage(argThat((Component message) -> plain.serialize(message)
                .contains("Loose 12 · Packed 30 · Need 22")));
        config.set("item-presentations", false);
        plugin.onCommand(viewer, command, "lv", packed);
        config.set("item-presentations", true);
        when(held.getAmount()).thenReturn(2, 3);
        plugin.onCommand(viewer, command, "lv", packed);
        plugin.onCommand(viewer, command, "lv", packed);
        verify(bag, times(2)).getStorageContents();
        components.verify(() -> ItemComponents.packedContents(box), times(2));
        verify(owner, never()).sendMessage(any(Component.class));
        verify(inventory, never()).getStorageContents();
        verify(copy, never()).computeTooltipLines(any(), any());
        verifyNoInteractions(shelves);
    }

    @Test
    void aHelperChecksTheSharedSnapshotWithoutABookOrSendingBackTheirStock() {
        faceEachOther();
        var wood = mock(Material.class);
        when(wood.isItem()).thenReturn(true);
        when(wood.name()).thenReturn("OAK_LOG");
        when(wood.translationKey()).thenReturn("block.minecraft.oak_log");
        var book = mock(WritableBookContent.class);
        when(held.getType()).thenReturn(Material.WRITABLE_BOOK);
        when(copy.getType()).thenReturn(Material.WRITABLE_BOOK);
        components.when(() -> ItemComponents.draft(held)).thenReturn(book);
        when(book.pages()).thenReturn(List.of(Filtered.of("?64x oak_log\n+page", null), Filtered.of("?1x diamond", null)));
        try (var types = mockStatic(Material.class, CALLS_REAL_METHODS)) {
            types.when(() -> Material.getMaterial("OAK_LOG")).thenReturn(wood);
            plugin.onCommand(owner, command, "lv", new String[]{"present", "private", "list"});
        }
        var bag = mock(PlayerInventory.class);
        var box = stack(Material.SHULKER_BOX, 1);
        var logs = stack(wood, 32);
        components.when(() -> ItemComponents.packedContents(box)).thenReturn(List.of(logs));
        when(viewer.getInventory()).thenReturn(bag);
        when(bag.getStorageContents()).thenReturn(new ItemStack[]{box, logs});
        String[] check = {"present", "ChEcK"};
        plugin.onCommand(viewer, command, "lv", check);
        plugin.onCommand(viewer, command, "lv", new String[]{"present", "check", "PACKED"});
        plugin.onCommand(viewer, command, "lv", check);
        var messages = org.mockito.ArgumentCaptor.forClass(Component.class);
        verify(viewer, times(3)).sendMessage(messages.capture());
        var results = messages.getAllValues();
        assertEquals(results.getFirst(), results.getLast());
        assertEquals(List.of(ClickEvent.copyToClipboard("?32x =oak_log")), results.getFirst().children().stream()
                .map(Component::clickEvent).filter(java.util.Objects::nonNull).toList());
        assertTrue(PlainTextComponentSerializer.plainText().serialize(results.get(1)).endsWith("oak_log · Ready"));
        verify(owner).sendMessage(any(Component.class));
        components.verify(() -> ItemComponents.draft(held));
        verify(inventory, never()).getStorageContents();
        when(inventory.getHeldItemSlot()).thenReturn(1);
        plugin.onCommand(viewer, command, "lv", check);
        verify(bag, times(3)).getStorageContents();
        assertNull(labels.presentations.offer(owner, viewer));
    }

    @Test
    void requestChecksRespectVisibilityAndStorageSwitchesAndLeavePersonalOffersAlone() {
        faceEachOther();
        var bag = mock(PlayerInventory.class);
        when(viewer.getInventory()).thenReturn(bag);
        var wood = mock(Material.class);
        when(wood.name()).thenReturn("OAK_LOG");
        when(wood.translationKey()).thenReturn("block.minecraft.oak_log");
        when(copy.getType()).thenReturn(wood);
        when(bag.getStorageContents()).thenReturn(new ItemStack[0]);
        when(bag.getItemInMainHand()).thenReturn(held);
        plugin.onCommand(viewer, command, "lv", new String[]{"present"});
        var own = labels.presentations.offer(viewer, owner);
        assertNotNull(own);
        String[] check = {"present", "check"};
        present();
        plugin.onCommand(viewer, command, "lv", check);
        plugin.onCommand(owner, command, "lv", new String[]{"present", "42"});
        HologramGroup.ACTIVITY.setHidden(viewer, true);
        plugin.onCommand(viewer, command, "lv", check);
        HologramGroup.ACTIVITY.setHidden(viewer, false);
        config.set("carried-storage", false);
        plugin.onCommand(viewer, command, "lv", new String[]{"present", "check", "packed"});
        when(viewer.isInvisible()).thenReturn(true, false);
        plugin.onCommand(viewer, command, "lv", check);
        verify(bag, never()).getStorageContents();
        plugin.onCommand(viewer, command, "lv", check);
        verify(bag).getStorageContents();
        verify(viewer).sendMessage(argThat((Component message) ->
                PlainTextComponentSerializer.plainText().serialize(message).contains("Need 42")));
        assertSame(own, labels.presentations.offer(viewer, owner));
    }

    private void shareFilteredList(Material material, Material iron) {
        faceEachOther();
        when(material.isItem()).thenReturn(true);
        when(material.name()).thenReturn("OAK_LOG");
        when(iron.isItem()).thenReturn(true);
        when(iron.name()).thenReturn("IRON_INGOT");
        var book = mock(WritableBookContent.class);
        when(held.getType()).thenReturn(Material.WRITABLE_BOOK);
        when(copy.getType()).thenReturn(Material.WRITABLE_BOOK);
        components.when(() -> ItemComponents.draft(held)).thenReturn(book);
        when(owner.getClientOption(ClientOption.TEXT_FILTERING_ENABLED)).thenReturn(true);
        String page = "private notes\n?64x oak log\n?16x =iron_ingot\n?4x minecraft:oak_log\n?secret\n?6x /tell\n+page";
        when(book.pages()).thenReturn(List.of(Filtered.of("?30x diamond", page), Filtered.of("?15x gold_ingot", null)));
        try (var types = mockStatic(Material.class, CALLS_REAL_METHODS)) {
            types.when(() -> Material.getMaterial("OAK_LOG")).thenReturn(material);
            types.when(() -> Material.getMaterial("IRON_INGOT")).thenReturn(iron);
            plugin.onCommand(owner, command, "lv", new String[]{"present", "PRIVATE", "LiSt"});
            types.verify(() -> Material.getMaterial("GOLD_INGOT"), never());
        }
    }

    @Test
    void aHelperCanOfferOneLineOfAPrivateListUntilTheSourceBookChanges() {
        var wood = mock(Material.class);
        var iron = mock(Material.class);
        shareFilteredList(wood, iron);
        var bag = mock(PlayerInventory.class);
        when(viewer.getInventory()).thenReturn(bag);
        String[] offer = {"present", "offer"};
        for (var type : List.of(wood, iron)) {
            var sample = stack(type, 24);
            var snapshot = stack(type, 24);
            when(sample.clone()).thenReturn(snapshot);
            when(snapshot.isSimilar(sample)).thenReturn(true);
            when(bag.getItemInMainHand()).thenReturn(sample);
            plugin.onCommand(viewer, command, "lv", offer);
            var reply = labels.presentations.offer(viewer, owner);
            assertNotNull(reply);
            assertSame(labels.presentations.offer(owner, viewer), reply.replyTo());
            assertEquals(Component.text(type == wood ? "Offered 24 · Requested 64" : "Offered 24 · Requested 16",
                    type == wood ? NamedTextColor.YELLOW : NamedTextColor.GREEN), reply.offered());
            labels.presentations.refresh();
            assertSame(reply, labels.presentations.offer(viewer, owner));
            verify(sample, never()).setAmount(anyInt());
        }
        verify(owner).sendMessage(any(Component.class));
        verify(inventory, never()).getStorageContents();
        verify(bag, never()).getStorageContents();
        when(copy.isSimilar(held)).thenReturn(false);
        labels.presentations.refresh();
        assertNull(labels.presentations.offer(viewer, owner));
        assertNull(labels.presentations.offer(owner, viewer));
    }

    @ParameterizedTest
    @ValueSource(strings = {"other-page", "unfiltered", "hidden", "activity", "not-recipient"})
    void listOffersAreLimitedToVisibleGoalsSharedWithThisHelper(String reason) {
        var iron = mock(Material.class);
        shareFilteredList(mock(Material.class), iron);
        var sample = stack(switch (reason) {
            case "other-page" -> Material.GOLD_INGOT;
            case "unfiltered" -> Material.DIAMOND;
            default -> iron;
        }, 1);
        if (reason.equals("hidden")) components.when(() -> ItemComponents.hidesName(sample)).thenReturn(true);
        if (reason.equals("activity")) HologramGroup.ACTIVITY.setHidden(viewer, true);
        if (reason.equals("not-recipient")) when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
        var bag = mock(PlayerInventory.class);
        when(viewer.getInventory()).thenReturn(bag);
        when(bag.getItemInMainHand()).thenReturn(sample);
        plugin.onCommand(viewer, command, "lv", new String[]{"present", "offer"});
        assertNull(labels.presentations.offer(viewer, owner));
        verify(sample, never()).clone();
        verify(owner).sendMessage(any(Component.class));
    }

    @Test
    void shelfAndPackedSearchOnlyMatchTheExactMaterialsInTheSharedSnapshot() {
        var material = mock(Material.class);
        var iron = mock(Material.class);
        shareFilteredList(material, iron);
        var third = mock(Player.class);
        when(third.getUniqueId()).thenReturn(UUID.randomUUID());
        when(owner.canSee(third)).thenReturn(true);
        assertNull(labels.presentations.offer(owner, third));
        HologramGroup.ACTIVITY.setHidden(viewer, true);
        assertNull(labels.presentations.request(viewer));
        HologramGroup.ACTIVITY.setHidden(viewer, false);
        var search = plugin.requestedSupply(viewer);
        assertNotNull(search);
        assertTrue(search.matches(stack(material, 1)));
        assertTrue(search.matches(stack(iron, 1)));
        assertFalse(search.matches(stack(Material.DIAMOND, 1)));
        assertFalse(search.matches(stack(Material.WRITABLE_BOOK, 1)));
        var hidden = stack(iron, 10);
        components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
        assertFalse(search.matches(hidden));
        var packed = mock(PlayerInventory.class);
        var box = stack(Material.BLUE_BUNDLE, 1);
        var logs = stack(material, 3);
        var ingots = stack(iron, 6);
        var renamed = stack(Material.STONE, 9);
        components.when(() -> ItemComponents.customName(renamed)).thenReturn(Component.text("Iron Ingot"));
        components.when(() -> ItemComponents.customName(box)).thenReturn(Component.text("Kit"));
        components.when(() -> ItemComponents.packedContents(box)).thenReturn(List.of(logs, ingots, hidden, renamed));
        when(packed.getStorageContents()).thenReturn(new ItemStack[0]);
        when(packed.getItemInOffHand()).thenReturn(box);
        var empty = stack(Material.AIR, 0);
        when(empty.isEmpty()).thenReturn(true);
        when(packed.getItemInMainHand()).thenReturn(empty);
        when(viewer.getInventory()).thenReturn(packed);
        var boxes = PackedLocator.locate(viewer, "lv", null, labels.presentations);
        assertEquals("Packed matches × 9\nOffhand · Kit × 9", PlainTextComponentSerializer.plainText().serialize(boxes));
        verify(inventory, never()).getStorageContents();
        when(copy.isSimilar(held)).thenReturn(false);
        assertNull(plugin.requestedSupply(viewer));
    }

    @Test
    void aSharedListShowsOnlyFilteredExactGoalsAndNeverBecomesAnItemOrSingleSupplyRequest() {
        shareFilteredList(mock(Material.class), mock(Material.class));
        var offer = labels.presentations.offer(owner, viewer);
        assertNotNull(offer);
        assertNull(new HoverLabels.Target(null, offer, 2).item());
        labels.refresh();
        verify(sender).spawnText(same(viewer), eq(55), any(), any(),
                eq(Component.text("Private supply list\nBook and quill · Empty offhand\nPress sneak for a copy", NamedTextColor.AQUA)),
                anyInt(), anyFloat(), anyFloat(), any());
        verify(copy, never()).computeTooltipLines(any(), any());
        verify(viewer, never()).sendMessage(any(Component.class));
        var bag = mock(PlayerInventory.class);
        var quill = stack(Material.WRITABLE_BOOK, 1);
        var offhand = mock(ItemStack.class);
        when(offhand.isEmpty()).thenReturn(true);
        when(viewer.getInventory()).thenReturn(bag);
        when(bag.getItemInOffHand()).thenReturn(offhand);
        labels.presentations.inspect(viewer, quill);
        var note = org.mockito.ArgumentCaptor.forClass(Component.class);
        verify(viewer).sendMessage(note.capture());
        assertEquals("Shared goals · 2 materials [Copy list]", PlainTextComponentSerializer.plainText().serialize(note.getValue()));
        assertEquals(ClickEvent.copyToClipboard("?64x =oak_log\n?16x =iron_ingot"), note.getValue().children().getLast().clickEvent());
        verify(inventory, never()).getStorageContents();
        verify(bag, never()).getStorageContents();
        components.verify(() -> ItemComponents.draft(quill), never());
        when(copy.isSimilar(held)).thenReturn(false);
        labels.presentations.inspect(viewer, quill);
        verify(viewer).sendMessage(any(Component.class));
        assertNull(labels.presentations.offer(owner, viewer));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aListAndAnOrdinaryBookCannotReuseEachOthersTooltip(boolean listFirst) {
        faceEachOther();
        var book = mock(WritableBookContent.class);
        components.when(() -> ItemComponents.draft(held)).thenReturn(book);
        when(held.getType()).thenReturn(Material.WRITABLE_BOOK);
        when(copy.getType()).thenReturn(Material.WRITABLE_BOOK);
        when(book.pages()).thenReturn(List.of(Filtered.of("?3x oak_log", null)));
        var wood = mock(Material.class);
        when(wood.isItem()).thenReturn(true);
        when(wood.name()).thenReturn("OAK_LOG");
        for (boolean list : List.of(listFirst, !listFirst)) {
            if (list) {
                try (var types = mockStatic(Material.class, CALLS_REAL_METHODS)) {
                    types.when(() -> Material.getMaterial("OAK_LOG")).thenReturn(wood);
                    plugin.onCommand(owner, command, "lv", new String[]{"present", "private", "list"});
                }
            } else present();
            labels.refresh();
        }
        var text = org.mockito.ArgumentCaptor.forClass(Component.class);
        verify(sender).updateText(same(viewer), eq(55), text.capture());
        var plain = PlainTextComponentSerializer.plainText().serialize(text.getValue());
        assertTrue(listFirst ? plain.equals("Gift") : plain.startsWith("Private supply list"), plain);
        verify(copy).computeTooltipLines(any(), same(viewer));
    }

    @ParameterizedTest
    @ValueSource(strings = {"hidden", "empty", "non-book", "no-quantities", "expired", "disabled"})
    void invalidOrExpiredListSharesReplaceAnyPreviousPresentation(String scenario) {
        faceEachOther();
        present();
        var book = mock(WritableBookContent.class);
        components.when(() -> ItemComponents.draft(held)).thenReturn(book);
        when(held.getType()).thenReturn(Material.WRITABLE_BOOK);
        when(book.pages()).thenReturn(List.of(Filtered.of("?64x oak log", null)));
        switch (scenario) {
            case "hidden" -> components.when(() -> ItemComponents.hidesName(held)).thenReturn(true);
            case "empty" -> when(book.pages()).thenReturn(List.of());
            case "non-book" -> when(held.getType()).thenReturn(Material.BOOK);
            case "no-quantities" -> when(book.pages()).thenReturn(List.of(Filtered.of("?oak log", null)));
        }
        var wood = mock(Material.class);
        when(wood.isItem()).thenReturn(true);
        when(wood.name()).thenReturn("OAK_LOG");
        try (var types = mockStatic(Material.class, CALLS_REAL_METHODS)) {
            types.when(() -> Material.getMaterial("OAK_LOG")).thenReturn(wood);
            labels.presentations.command(owner, "lv", new String[]{"present", "private", "list"}, null, !scenario.equals("disabled"), true);
        }
        if (scenario.equals("expired")) {
            assertNotNull(labels.presentations.offer(owner, viewer));
            for (int i = 0; i < 400; i += HoverLabels.PERIOD) labels.presentations.refresh();
        }
        assertNull(labels.presentations.offer(owner, viewer));
        verify(viewer, never()).sendMessage(any(Component.class));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void onlyExplicitShortfallsLeaveTheOwnersFirstPageAndStayFixedUntilReshared(boolean packed) {
        faceEachOther();
        var wood = mock(Material.class);
        when(wood.name()).thenReturn("OAK_LOG");
        when(wood.isItem()).thenReturn(true);
        var iron = mock(Material.class);
        when(iron.name()).thenReturn("IRON_INGOT");
        when(iron.isItem()).thenReturn(true);
        var book = mock(WritableBookContent.class);
        components.when(() -> ItemComponents.draft(held)).thenReturn(book);
        when(held.getType()).thenReturn(Material.WRITABLE_BOOK);
        when(owner.getClientOption(ClientOption.TEXT_FILTERING_ENABLED)).thenReturn(true);
        when(book.pages()).thenReturn(List.of(
                Filtered.of("?42x iron_ingot", "?64x oak_log\n?1x iron_ingot\nnotes\n+page"),
                Filtered.of("?50x diamond", null)));
        var loose = stack(wood, 15);
        var ironInHand = stack(iron, 2);
        var box = stack(Material.SHULKER_BOX, 1);
        var inside = stack(wood, 10);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{held, loose, box});
        when(inventory.getItemInOffHand()).thenReturn(ironInHand);
        components.when(() -> ItemComponents.packedContents(box)).thenReturn(List.of(inside));
        var args = packed ? new String[]{"present", "private", "missing", "PACKED"}
                : new String[]{"present", "PRIVATE", "Missing"};
        try (var types = mockStatic(Material.class, CALLS_REAL_METHODS)) {
            types.when(() -> Material.getMaterial("OAK_LOG")).thenReturn(wood);
            types.when(() -> Material.getMaterial("IRON_INGOT")).thenReturn(iron);
            plugin.onCommand(owner, command, "lv", args);
            int remaining = packed ? 39 : 49;
            when(loose.getAmount()).thenReturn(64);
            var offer = labels.presentations.offer(owner, viewer);
            assertEquals(Map.of(wood, (long) remaining), offer.shared().goals());
            assertEquals(ClickEvent.copyToClipboard("?" + remaining + "x =oak_log"), offer.list().children().getLast().clickEvent());
            assertEquals(remaining, offer.goalFor(wood));
            assertEquals(0, offer.goalFor(iron));
            assertFalse(offer.list().toString().contains("notes"));
            plugin.onCommand(owner, command, "lv", args);
            assertNull(labels.presentations.offer(owner, viewer));
            verify(owner).sendMessage(argThat((Component c) -> PlainTextComponentSerializer.plainText().serialize(c)
                    .startsWith("No shortages")));
        }
        verify(viewer, never()).sendMessage(any(Component.class));
        verify(viewer, never()).getInventory();
        components.verify(() -> ItemComponents.packedContents(box), times(packed ? 1 : 0));
    }

    @ParameterizedTest
    @ValueSource(strings = {"off", "hidden", "invalid", "no-target"})
    void aBlockedShortageRequestEndsThePreviousOfferWithoutReadingStock(String reason) {
        faceEachOther();
        present();
        var args = new String[]{"present", "private", "missing", "packed"};
        switch (reason) {
            case "off" -> config.set("carried-storage", false);
            case "hidden" -> HologramGroup.ACTIVITY.setHidden(owner, true);
            case "invalid" -> args[3] = "all";
            case "no-target" -> when(owner.isTrackedBy(viewer)).thenReturn(false);
            default -> fail();
        }
        plugin.onCommand(owner, command, "lv", args);
        assertNull(labels.presentations.offer(owner, viewer));
        verify(inventory, never()).getStorageContents();
        verify(viewer, never()).sendMessage(any(Component.class));
    }

    @Test
    void aShoppingListOffersPrivateDraftsForExactShortfallsOnly() {
        var wood = mock(Material.class);
        var iron = mock(Material.class);
        when(wood.name()).thenReturn("OAK_LOG");
        when(wood.isItem()).thenReturn(true);
        when(wood.translationKey()).thenReturn("block.minecraft.oak_log");
        when(iron.isItem()).thenReturn(true);
        when(iron.translationKey()).thenReturn("item.minecraft.iron_ingot");
        var book = mock(WritableBookContent.class);
        when(held.getType()).thenReturn(Material.WRITABLE_BOOK);
        components.when(() -> ItemComponents.draft(held)).thenReturn(book);
        when(owner.getClientOption(ClientOption.TEXT_FILTERING_ENABLED)).thenReturn(true);
        String page = "private notes\n?64x oak log\n+page";
        when(book.pages()).thenReturn(List.of(Filtered.of("?30x diamond", page),
                Filtered.of("?15x gold", "?4x iron_ingot\n?2x minecraft:oak_log\n?secret\n?6x /help")));
        var logs = stack(wood, 12);
        var hidden = stack(wood, 52);
        var offhand = stack(wood, 3);
        components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
        var storage = new ItemStack[]{logs, held, hidden, stack(iron, 16), null, stack(Material.STRIPPED_OAK_LOG, 64)};
        when(inventory.getStorageContents()).thenReturn(storage);
        when(inventory.getHeldItemSlot()).thenReturn(1);
        when(inventory.getItemInOffHand()).thenReturn(offhand);
        try (var types = mockStatic(Material.class, CALLS_REAL_METHODS)) {
            types.when(() -> Material.getMaterial("OAK_LOG")).thenReturn(wood);
            types.when(() -> Material.getMaterial("IRON_INGOT")).thenReturn(iron);
            plugin.onCommand(owner, command, "lv", new String[]{"present", "LiSt"});
            types.verify(() -> Material.getMaterial("DIAMOND"), never());
            types.verify(() -> Material.getMaterial("GOLD"), never());
        }
        var message = org.mockito.ArgumentCaptor.forClass(Component.class);
        verify(owner).sendMessage(message.capture());
        String plain = PlainTextComponentSerializer.plainText().serialize(message.getValue());
        assertTrue(plain.contains("oak_log · Need 49 [Nearby] [Private]"), plain);
        assertTrue(plain.contains("iron_ingot · Ready"), plain);
        assertFalse(plain.contains("secret") || plain.contains("/help") || plain.contains("private notes"));
        var options = message.getValue().children().stream().filter(part -> part.clickEvent() != null).toList();
        assertEquals(List.of(ClickEvent.suggestCommand("/lv present 49 oak_log"),
                ClickEvent.suggestCommand("/lv present private 49 oak_log"),
                ClickEvent.copyToClipboard("?49x =oak_log")), options.stream().map(Component::clickEvent).toList());
        assertEquals(Component.text("/lv present private 49 oak_log"), options.get(1).hoverEvent().value());
        assertEquals(Component.text("Paste into a book and quill\n?49x =oak_log"), options.getLast().hoverEvent().value());
        assertNull(labels.presentations.offer(owner, viewer));
        verify(owner, never()).getEyeLocation();
        verify(inventory).getStorageContents();
        verify(held, never()).clone();
        verify(held, never()).computeTooltipLines(any(), any());
        verifyNoInteractions(sender);
    }

    @Test
    void measurementListsIncludeTheSelectedSampleAndRespectStorageAndPresentationSettings() {
        var type = mock(Material.class);
        when(type.name()).thenReturn("OAK_STAIRS");
        when(type.translationKey()).thenReturn("block.minecraft.oak_stairs");
        var selected = stack(type, 12);
        var loose = stack(type, 10);
        var box = stack(Material.SHULKER_BOX, 2);
        var inside = stack(type, 20);
        var hidden = stack(type, 64);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{selected, hidden, box});
        when(inventory.getItemInOffHand()).thenReturn(loose);
        components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
        components.when(() -> ItemComponents.packedContents(box)).thenReturn(List.of(inside));
        var parts = java.util.Map.of(type, 66L);
        var ordinary = new RequestPlan(false, true).supplies(inventory, "lv", parts);
        var events = ordinary.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList();
        assertEquals(List.of(ClickEvent.suggestCommand("/lv present 44 oak_stairs"),
                ClickEvent.suggestCommand("/lv present private 44 oak_stairs"), ClickEvent.copyToClipboard("?44x =oak_stairs")), events);
        components.verify(() -> ItemComponents.packedContents(box), never());
        var packed = new RequestPlan(true, false).supplies(inventory, "lumiview", parts);
        assertEquals(List.of(ClickEvent.copyToClipboard("?4x =oak_stairs")),
                packed.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList());
        assertFalse(PlainTextComponentSerializer.plainText().serialize(packed).contains("draft"));
        when(selected.getAmount()).thenReturn(16);
        var ready = new RequestPlan(true, true).supplies(inventory, "lv", parts);
        assertTrue(PlainTextComponentSerializer.plainText().serialize(ready).endsWith("oak_stairs · Ready"));
        verify(hidden, never()).getAmount();
        verify(inventory, times(3)).getStorageContents();
    }

    @Test
    void aBuilderCanRequestTheFullTrackWithoutOpeningTheSurveyOrInventory() {
        faceEachOther();
        var worldId = UUID.randomUUID();
        when(world.getUID()).thenReturn(worldId);
        bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
        var survey = new ActivityLabels(null, sender);
        var first = new Location(world, 4, 63, 6);
        var last = new Location(world, 4, 63, 21);
        var cart = stack(Material.MINECART, 1);
        var snapshot = stack(Material.MINECART, 1);
        when(cart.clone()).thenReturn(snapshot);
        when(snapshot.isSimilar(cart)).thenReturn(true);
        when(held.getType()).thenReturn(Material.STRING);
        when(inventory.getItemInOffHand()).thenReturn(cart);
        survey.measure(owner, first, first);
        survey.measure(owner, last, last);
        when(activity.planRequest(owner)).thenAnswer(c -> survey.planRequest(owner));
        plugin.onCommand(owner, command, "alias", new String[]{"measure", "Request"});
        var offer = labels.presentations.offer(owner, viewer);
        assertNotNull(offer);
        assertEquals(Map.of(Material.RAIL, 16L), offer.shared().goals());
        assertEquals(ClickEvent.copyToClipboard("?16x =rail"), offer.list().children().getLast().clickEvent());
        assertNull(survey.viewMeasurement(viewer, "alias"));
        assertNotNull(labels.presentations.request(viewer));
        verify(inventory, never()).getStorageContents();
        verify(viewer, never()).sendMessage(any(Component.class));
        verify(viewer, never()).getInventory();
        when(snapshot.isSimilar(cart)).thenReturn(false);
        assertNull(labels.presentations.request(viewer));
        when(snapshot.isSimilar(cart)).thenReturn(true);
        assertNull(labels.presentations.request(viewer));
        components.when(() -> ItemComponents.hidesName(cart)).thenReturn(true);
        assertNull(survey.planRequest(owner));
    }

    @ParameterizedTest
    @ValueSource(strings = {"measurement-sharing", "block-measurements", "item-presentations", "hidden", "builder-hidden", "miss"})
    void unavailableBuildRequestsDoNotReadThePlan(String option) {
        faceEachOther();
        if (option.equals("hidden")) HologramGroup.ACTIVITY.setHidden(viewer, true);
        else if (option.equals("builder-hidden")) HologramGroup.ACTIVITY.setHidden(owner, true);
        else if (option.equals("miss")) when(viewer.canSee(owner)).thenReturn(false);
        else config.set(option, false);
        plugin.onCommand(owner, command, "lv", new String[]{"measure", "request"});
        verify(activity, never()).planRequest(any());
        verify(viewer, never()).getInventory();
        assertNull(labels.presentations.offer(owner, viewer));
    }

    @Test
    void personalAndGuestMaterialListsRespectIndependentServerSettings() {
        config.set("measurement-sharing", false);
        plugin.onCommand(owner, command, "lv", new String[]{"measure", "VIEW", "List"});
        plugin.onCommand(owner, command, "lv", new String[]{"measure", "view", "packed"});
        config.set("carried-storage", false);
        plugin.onCommand(owner, command, "lv", new String[]{"measure", "packed"});
        verifyNoInteractions(activity);
        plugin.onCommand(owner, command, "lv", new String[]{"measure", "LIST"});
        verify(activity).measurementSupplies(owner, "lv", false, new RequestPlan(false, true));
        config.set("measurement-sharing", true);
        config.set("carried-storage", true);
        config.set("item-presentations", false);
        plugin.onCommand(owner, command, "lumiview", new String[]{"measure", "VIEW", "PACKED"});
        verify(activity).measurementSupplies(owner, "lumiview", true, new RequestPlan(true, false));
        config.set("block-measurements", false);
        plugin.onCommand(owner, command, "lv", new String[]{"measure", "list"});
        verifyNoMoreInteractions(activity);
        verifyNoInteractions(inventory);
    }

    @Test
    void packedListCountsVisibleUnitsOncePerBoxAndStopsAsSoonAsTheListIsReady() {
        var wood = mock(Material.class);
        when(wood.name()).thenReturn("OAK_LOG");
        when(wood.isItem()).thenReturn(true);
        when(wood.translationKey()).thenReturn("block.minecraft.oak_log");
        var book = mock(WritableBookContent.class);
        when(held.getType()).thenReturn(Material.WRITABLE_BOOK);
        components.when(() -> ItemComponents.draft(held)).thenReturn(book);
        when(book.pages()).thenReturn(List.of(Filtered.of("?64x oak log", null)));
        var logs = stack(wood, 10);
        var loose = stack(wood, 4);
        var hidden = stack(wood, 64);
        var box = stack(Material.SHULKER_BOX, 2);
        var nested = stack(Material.BUNDLE, 1);
        var hand = stack(Material.LIME_BUNDLE, 1);
        var locked = stack(Material.PINK_SHULKER_BOX, 1);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{held, locked, box, box, loose});
        when(inventory.getItemInOffHand()).thenReturn(hand);
        components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
        components.when(() -> ItemComponents.packedContents(box)).thenReturn(List.of(logs, hidden, nested));
        components.when(() -> ItemComponents.packedContents(hand)).thenReturn(List.of(logs));
        var args = new String[]{"present", "list", "PACKED"};
        try (var types = mockStatic(Material.class, CALLS_REAL_METHODS)) {
            types.when(() -> Material.getMaterial("OAK_LOG")).thenReturn(wood);
            plugin.onCommand(owner, command, "lumiview", args);
            verify(owner).sendMessage(argThat((Component message) -> message.children().stream().map(Component::clickEvent)
                    .filter(java.util.Objects::nonNull).toList().equals(List.of(
                            ClickEvent.suggestCommand("/lumiview present 10 oak_log"),
                            ClickEvent.suggestCommand("/lumiview present private 10 oak_log"),
                            ClickEvent.copyToClipboard("?10x =oak_log")))));
            when(loose.getAmount()).thenReturn(24);
            plugin.onCommand(owner, command, "lv", args);
            when(loose.getAmount()).thenReturn(64);
            plugin.onCommand(owner, command, "lv", args);
            verify(owner, times(2)).sendMessage(argThat((Component message) ->
                    PlainTextComponentSerializer.plainText().serialize(message).endsWith("oak_log · Ready")
                            && message.children().stream().noneMatch(part -> part.clickEvent() != null)));
        }
        components.verify(() -> ItemComponents.packedContents(locked), times(2));
        components.verify(() -> ItemComponents.packedContents(box), times(2));
        components.verify(() -> ItemComponents.packedContents(hand));
        components.verify(() -> ItemComponents.packedContents(nested), never());
        verify(inventory, times(3)).getStorageContents();
        verifyNoInteractions(sender);
    }

    @Test
    void missingListKeepsPageOrderAndExactQuantitiesWithoutChangingTheGoals() {
        var book = mock(WritableBookContent.class);
        when(held.getType()).thenReturn(Material.WRITABLE_BOOK);
        when(book.pages()).thenReturn(List.of(Filtered.of("?999999999x stone\n?1x dirt\n?25x apple\n?4x stone", null)));
        components.when(() -> ItemComponents.draft(held)).thenReturn(book);
        var stone = mock(Material.class);
        var dirt = mock(Material.class);
        var apple = mock(Material.class);
        var storage = new ItemStack[]{held, stack(dirt, 1), stack(apple, 12)};
        when(inventory.getStorageContents()).thenReturn(storage);
        try (var types = mockStatic(Material.class, CALLS_REAL_METHODS)) {
            for (var entry : java.util.Map.of("STONE", stone, "DIRT", dirt, "APPLE", apple).entrySet()) {
                var type = entry.getValue();
                when(type.name()).thenReturn(entry.getKey());
                when(type.isItem()).thenReturn(true);
                when(type.translationKey()).thenReturn(entry.getKey());
                types.when(() -> Material.getMaterial(entry.getKey())).thenReturn(type);
            }
            var targets = RequestPlan.read(owner, "lv", false).children().stream().map(Component::clickEvent)
                    .filter(java.util.Objects::nonNull).toList();
            assertEquals(ClickEvent.copyToClipboard("?999999999x =stone\n?13x =apple"), targets.getLast());
            assertEquals(ClickEvent.copyToClipboard("?999999999x =stone\n?1x =dirt\n?25x =apple"),
                    RequestPlan.share(owner, held, null).text().children().getLast().clickEvent());
        }
        verify(inventory).getStorageContents();
    }

    @Test
    void disabledOrHiddenStorageNeverParsesTheBookOrCountsTheInventory() {
        var args = new String[]{"present", "list", "packed"};
        config.set("carried-storage", false);
        plugin.onCommand(owner, command, "lv", args);
        config.set("carried-storage", true);
        HologramGroup.ACTIVITY.setHidden(owner, true);
        plugin.onCommand(owner, command, "lv", args);
        HologramGroup.ACTIVITY.setHidden(owner, false);
        plugin.onCommand(owner, command, "lv", new String[]{"present", "list", "other"});
        config.set("item-presentations", false);
        plugin.onCommand(owner, command, "lv", args);
        verify(owner, never()).getInventory();
        verifyNoInteractions(inventory, held);
    }

    @Test
    void listPlanningLeavesAnExistingOfferAloneAndSkipsIneligibleNotesBeforeCounting() {
        present();
        var existing = labels.presentations.offer(owner, viewer);
        assertNotNull(existing);
        var args = new String[]{"present", "list"};
        when(held.getType()).thenReturn(Material.WRITTEN_BOOK);
        plugin.onCommand(owner, command, "lv", args);
        when(held.getType()).thenReturn(Material.WRITABLE_BOOK);
        components.when(() -> ItemComponents.hidesName(held)).thenReturn(true);
        plugin.onCommand(owner, command, "lv", args);
        components.verify(() -> ItemComponents.draft(held), never());
        verify(inventory, never()).getStorageContents();
        assertSame(existing, labels.presentations.offer(owner, viewer));
        verify(held).clone();
    }

    @Test
    void malformedExactGoalsCannotTurnIntoDifferentSharedItems() {
        var wood = mock(Material.class);
        when(wood.name()).thenReturn("OAK_LOG");
        when(wood.isItem()).thenReturn(true);
        var draft = mock(WritableBookContent.class);
        when(held.getType()).thenReturn(Material.WRITABLE_BOOK);
        components.when(() -> ItemComponents.draft(held)).thenReturn(draft);
        when(draft.pages()).thenReturn(List.of(Filtered.of("?1x =minecraft:minecraft:oak_log\n?2x =oaK_log\n?9x oaK_log\n?3x =oak_log", null)));
        try (var types = mockStatic(Material.class, CALLS_REAL_METHODS)) {
            types.when(() -> Material.getMaterial("OAK_LOG")).thenReturn(wood);
            var shared = RequestPlan.share(owner, held, null);
            assertEquals(ClickEvent.copyToClipboard("?3x =oak_log"), shared.text().children().getLast().clickEvent());
        }
    }

    @Test
    void typedIdsDoNotFoldLookalikesOrExpandIntoOtherMaterials() {
        try (var types = mockStatic(Material.class)) {
            for (var input : List.of("glaß", "ſtone", "ıron_ingot", "mınecraft:stone")) {
                assertNull(ItemIds.parse(input), input);
            }
            types.verifyNoInteractions();
        }
        var items = new java.util.TreeSet<>(List.of("kelp"));
        assertTrue(ItemIds.complete(items, new String[]{"present", "1", "Ke"}, 2).isEmpty());
    }

    @Test
    void tabCompletionKeepsTheNamespaceAndOnlyReplacesTheLastWord() {
        var items = new java.util.TreeSet<>(List.of("light_blue_terracotta", "light_blue_wool", "light_gray_wool", "oak_log"));
        assertEquals(List.of("minecraft:oak_log"),
                ItemIds.complete(items, new String[]{"present", "1", "MINECRAFT:OAK"}, 2));
        assertEquals(List.of("blue_terracotta", "blue_wool"),
                ItemIds.complete(items, new String[]{"present", "12", "light", "BL"}, 2));
        assertEquals(List.of("wool"),
                ItemIds.complete(items, new String[]{"present", "12", "minecraft:light", "blue", "w"}, 2));
        assertEquals(List.of("wool"),
                ItemIds.complete(items, new String[]{"present", "12", "light_gray", ""}, 2));
        assertEquals(List.of("blue_terracotta", "blue_wool"),
                ItemIds.complete(items, new String[]{"present", "private", "12", "light", "b"}, 3));
        assertTrue(ItemIds.complete(items, new String[]{"present", "12", "other:oak"}, 2).isEmpty());
        for (int i = 0; i < 200; i++) items.add("item_" + i);
        var results = ItemIds.complete(items, new String[]{"present", "12", "item"}, 2);
        assertEquals(32, results.size());
        assertEquals("item_0", results.getFirst());
        verifyNoInteractions(inventory, held);
    }

    @Test
    void requestByNameUsesAnEmptySlotAndNeverInspectsASample() {
        aimAtOwner();
        var wood = mock(Material.class);
        when(wood.translationKey()).thenReturn("block.minecraft.oak_log");
        when(wood.isItem()).thenReturn(true);
        when(held.isEmpty()).thenReturn(true);
        var bag = mock(PlayerInventory.class);
        when(viewer.getInventory()).thenReturn(bag);
        var logs = stack(wood, 7);
        when(bag.getStorageContents()).thenReturn(new ItemStack[]{logs});
        try (var types = mockStatic(Material.class, CALLS_REAL_METHODS)) {
            types.when(() -> Material.getMaterial("OAK_LOG")).thenReturn(wood);
            plugin.onCommand(owner, command, "lv", new String[]{"present", "16", "MineCraft:OAK", "log"});
        }
        var offer = labels.presentations.offer(owner, viewer);
        assertNotNull(offer);
        assertNull(offer.sample());
        assertEquals(16, offer.requested());
        assertEquals(ShelfSearch.request(wood), plugin.requestedSupply(viewer));
        labels.refresh();
        labels.refresh();
        var header = Component.text("Looking for · ", NamedTextColor.AQUA)
                .append(Component.translatable(wood, NamedTextColor.WHITE));
        verify(sender).spawnText(same(viewer), eq(55), any(), any(),
                eq(header.appendNewline().append(new ItemPresentations.Supplies(16, 7).line())),
                anyInt(), anyFloat(), anyFloat(), any());
        verify(sender, never()).updateText(any(), anyInt(), any());
        plugin.onCommand(owner, command, "lv", new String[]{"present", "status"});
        verify(owner).sendMessage(argThat((Component text) -> PlainTextComponentSerializer.plainText().serialize(text)
                .endsWith("Hotbar 1 · block.minecraft.oak_log · Empty hand\nRequested × 16")));
        when(held.isEmpty()).thenReturn(false);
        assertNull(plugin.requestedSupply(viewer));
        labels.refresh();
        verify(sender).destroy(viewer, 55);
        verify(held, never()).clone();
        verify(inventory, never()).getStorageContents();
        verify(copy, never()).computeTooltipLines(any(), any());
    }

    @Test
    void switchingBetweenARequestAndAnActualItemRefreshesTheLabelInBothDirections() {
        var wood = mock(Material.class);
        when(wood.translationKey()).thenReturn("block.minecraft.oak_log");
        when(wood.isItem()).thenReturn(true);
        when(copy.getType()).thenReturn(wood);
        var bag = mock(PlayerInventory.class);
        when(viewer.getInventory()).thenReturn(bag);
        when(bag.getStorageContents()).thenReturn(new ItemStack[0]);
        present();
        labels.refresh();
        try (var types = mockStatic(Material.class, CALLS_REAL_METHODS)) {
            types.when(() -> Material.getMaterial("OAK_LOG")).thenReturn(wood);
            when(held.isEmpty()).thenReturn(true);
            plugin.onCommand(owner, command, "lv", new String[]{"present", "32", "oak_log"});
        }
        labels.refresh();
        when(held.isEmpty()).thenReturn(false);
        present();
        labels.refresh();
        verify(sender, times(2)).updateText(same(viewer), eq(55), any());
        verify(copy, times(2)).computeTooltipLines(any(), same(viewer));
    }

    @Test
    void rejectedMaterialNamesNeverShareTheHeldItemInstead() {
        var item = mock(Material.class);
        var air = mock(Material.class);
        when(item.isItem()).thenReturn(true);
        when(air.isItem()).thenReturn(true);
        when(air.isAir()).thenReturn(true);
        try (var types = mockStatic(Material.class, CALLS_REAL_METHODS)) {
            types.when(() -> Material.getMaterial("OAK_LOG")).thenReturn(item);
            types.when(() -> Material.getMaterial("WATER")).thenReturn(mock(Material.class));
            types.when(() -> Material.getMaterial("AIR")).thenReturn(air);
            for (var id : List.of("legacy_oak_log", "mods:oak_log", "oak_log!", "water", "air", "oak_log")) {
                plugin.onCommand(owner, command, "lv", new String[]{"present", "1", id});
                assertNull(labels.presentations.offer(owner, viewer));
            }
        }
        verify(owner).getInventory();
        verify(held, never()).clone();
    }

    @Test
    void onlyAnExplicitQuantityAllowsNearbyHelpersToSearchByMaterial() {
        assertNull(labels.presentations.request(viewer));
        verify(viewer, never()).getEyeLocation();
        aimAtOwner();
        present();
        assertNull(plugin.requestedSupply(viewer));
        verify(owner).getInventory();
        plugin.onCommand(owner, command, "lv", new String[]{"present", "64"});
        assertEquals(ShelfSearch.request(Material.OAK_LOG), plugin.requestedSupply(viewer));
        config.set("item-presentations", false);
        assertNull(plugin.requestedSupply(viewer));
        config.set("item-presentations", true);
        plugin.onCommand(owner, command, "lv", new String[]{"present", "stop"});
        assertNull(plugin.requestedSupply(viewer));
        verify(viewer, never()).getInventory();
        verify(inventory, never()).getStorageContents();
        verify(copy, never()).computeTooltipLines(any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"wall", "distant", "untracked", "invisible", "hidden-owner", "hidden-helper", "changed",
            "slot", "owner-off", "helper-off", "dead", "timeout"})
    void shelfRequestsCheckConsentAndVisibilityAgainBetweenHoverUpdates(String reason) {
        aimAtOwner();
        plugin.onCommand(owner, command, "lv", new String[]{"present", "16"});
        switch (reason) {
            case "wall" -> when(world.rayTrace(any(), any(), eq(5d), any(), eq(false), eq(0d), any()))
                    .thenReturn(new RayTraceResult(new Vector(4, 65, 4)));
            case "distant" -> when(world.rayTrace(any(), any(), eq(5d), any(), eq(false), eq(0d), any()))
                    .thenReturn(new RayTraceResult(new Vector(4, 65, 8.01), owner));
            case "untracked" -> when(owner.isTrackedBy(viewer)).thenReturn(false);
            case "invisible" -> when(owner.isInvisible()).thenReturn(true);
            case "hidden-owner" -> when(viewer.canSee((Entity) owner)).thenReturn(false);
            case "hidden-helper" -> when(owner.canSee(viewer)).thenReturn(false);
            case "changed" -> when(held.getAmount()).thenReturn(2, 3);
            case "slot" -> when(inventory.getHeldItemSlot()).thenReturn(2, 0);
            case "owner-off" -> HologramGroup.HOVER.setHidden(owner, true);
            case "helper-off" -> HologramGroup.HOVER.setHidden(viewer, true);
            case "dead" -> when(owner.isDead()).thenReturn(true);
            case "timeout" -> {
                for (int i = 0; i < 200; i++) labels.presentations.refresh();
            }
        }
        assertNull(plugin.requestedSupply(viewer));
        assertNull(plugin.requestedSupply(viewer));
        verify(copy, never()).getType();
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "+2", "0", "0001", "1.5", "64x", "1000000000", "9223372036854775808", " "})
    void invalidRequestsLeaveTheActivePresentationAlone(String amount) {
        present();
        assertTrue(plugin.onCommand(owner, command, "lv", new String[]{"present", amount}));
        assertEquals(0, labels.presentations.offer(owner, viewer).requested());
        verify(owner).getInventory();
        verify(held).clone();
    }

    @ParameterizedTest
    @CsvSource({"FILL,5,3,4,48", "shell,5,3,4,42", "BoRdEr,5,1,4,2", "border,1,5,4,2", "border,5,4,1,2",
            "FrAmE,5,3,4,20", "frame,2,8,8,44", "fill,1000000011,1,1,999999999"})
    void buildersCanRequestExactlyTheShortfallWithoutSharingTheirSurvey(String shape, long x, long y, long z, int missing) {
        when(activity.lastSize(owner)).thenReturn(new BlockMeasurements.Size(x, y, z));
        components.when(() -> ItemComponents.visibleBlock(held)).thenReturn(true);
        var more = stack(Material.STONE, 7);
        var named = stack(Material.STONE, 63);
        var offhand = stack(Material.STONE, 2);
        when(held.getType()).thenReturn(Material.STONE);
        when(held.isSimilar(held)).thenReturn(true);
        when(held.isSimilar(more)).thenReturn(true);
        when(held.isSimilar(offhand)).thenReturn(true);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{held, null, more, named});
        when(inventory.getItemInOffHand()).thenReturn(offhand);
        assertTrue(plugin.onCommand(owner, command, "lv", new String[]{"present", shape}));
        var offer = labels.presentations.offer(owner, viewer);
        assertNotNull(offer);
        assertSame(copy, offer.sample());
        assertEquals(missing, offer.requested());
        assertEquals(400, offer.until());
        verify(activity).lastSize(owner);
        verifyNoMoreInteractions(activity);
        verifyNoInteractions(sender);
        verify(viewer, never()).getInventory();
        verify(held, never()).setAmount(anyInt());
        verify(offhand, never()).setAmount(anyInt());
    }

    @ParameterizedTest
    @ValueSource(strings = {"none", "disabled", "invisible", "hidden", "excess", "enough", "huge", "flat", "narrow", "solid", "flat-frame", "solid-frame"})
    void invalidOrUnnecessaryBuildRequestsShareNothing(String reason) {
        var size = new BlockMeasurements.Size(5, 4, 3);
        String shape = "fill";
        switch (reason) {
            case "none" -> size = null;
            case "disabled" -> config.set("block-measurements", false);
            case "invisible" -> when(owner.isInvisible()).thenReturn(true);
            case "hidden" -> {}
            case "excess" -> size = new BlockMeasurements.Size(1, 1, 1);
            case "enough" -> size = new BlockMeasurements.Size(3, 1, 1);
            case "huge" -> size = new BlockMeasurements.Size(4_294_967_296L, 400, 4_294_967_296L);
            case "flat" -> {
                size = new BlockMeasurements.Size(5, 1, 4);
                shape = "shell";
            }
            case "narrow" -> {
                size = new BlockMeasurements.Size(5, 1, 2);
                shape = "border";
            }
            case "solid" -> shape = "border";
            case "flat-frame", "solid-frame" -> {
                size = reason.equals("flat-frame") ? new BlockMeasurements.Size(8, 1, 8) : new BlockMeasurements.Size(2, 2, 8);
                shape = "frame";
            }
            default -> fail(reason);
        }
        when(activity.lastSize(owner)).thenReturn(size);
        components.when(() -> ItemComponents.visibleBlock(held)).thenReturn(!reason.equals("hidden"));
        when(held.isSimilar(held)).thenReturn(true);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{held});
        assertTrue(plugin.onCommand(owner, command, "lv", new String[]{"present", shape}));
        assertNull(labels.presentations.offer(owner, viewer));
        verify(held, never()).clone();
        if (!List.of("excess", "enough", "huge").contains(reason)) verify(inventory, never()).getStorageContents();
    }

    private static ItemStack stack(Material type, int amount) {
        var item = mock(ItemStack.class);
        when(item.getType()).thenReturn(type);
        when(item.getAmount()).thenReturn(amount);
        return item;
    }

    private static Component request(int amount, int carried, NamedTextColor color) {
        return Component.empty().append(Component.text("Gift")).appendNewline()
                .append(Component.text("Requested × " + amount, NamedTextColor.GOLD)
                        .appendNewline().append(Component.text("You carry " + carried + " of this type", color)));
    }

    @Test
    void helperTotalsExcludeConcealedStorageAndOffhandStacksJustLikeShelfSearch() {
        var bag = mock(PlayerInventory.class);
        var hidden = stack(Material.OAK_LOG, 32);
        var renamed = stack(Material.OAK_LOG, 5);
        var other = stack(Material.SPRUCE_LOG, 64);
        when(viewer.getInventory()).thenReturn(bag);
        when(bag.getStorageContents()).thenReturn(new ItemStack[]{hidden, other, null, renamed});
        when(bag.getItemInOffHand()).thenReturn(hidden);
        components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
        var counts = labels.presentations.supplies(viewer, Material.OAK_LOG, 16, null);
        assertEquals(new ItemPresentations.Supplies(16, 5), counts);
        verify(hidden, never()).getAmount();
        components.verify(() -> ItemComponents.hidesName(other), never());
    }

    @Test
    void countsArePrivateToEachViewerAndOnlyRefreshOnDemandAndEveryHalfSecond() {
        var guest = mock(Player.class);
        var bag = mock(PlayerInventory.class);
        var empty = mock(PlayerInventory.class);
        var renamed = stack(Material.OAK_LOG, 13);
        var offhand = stack(Material.OAK_LOG, 17);
        var other = stack(Material.SPRUCE_LOG, 64);
        var air = stack(Material.AIR, 0);
        when(viewer.getInventory()).thenReturn(bag);
        when(bag.getStorageContents()).thenReturn(new ItemStack[]{null, renamed, other});
        when(bag.getItemInOffHand()).thenReturn(offhand);
        when(guest.getInventory()).thenReturn(empty);
        when(empty.getStorageContents()).thenReturn(new ItemStack[36]);
        when(empty.getItemInOffHand()).thenReturn(air);
        when(guest.getUniqueId()).thenReturn(UUID.randomUUID());
        when(guest.getEyeLocation()).thenAnswer(call -> new Location(world, 4, 65, 3));
        when(guest.isSneaking()).thenReturn(true);
        when(guest.isChunkSent(0L)).thenReturn(true);
        when(guest.canSee((Entity) owner)).thenReturn(true);
        when(owner.canSee(guest)).thenReturn(true);
        when(owner.isTrackedBy(guest)).thenReturn(true);
        when(copy.getType()).thenReturn(Material.OAK_LOG);
        when(copy.computeTooltipLines(any(), same(guest))).thenReturn(List.of(Component.text("Gift")));
        bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(viewer, guest));
        assertTrue(plugin.onCommand(owner, command, "lv", new String[]{"present", "64"}));
        for (int i = 0; i < 4; i++) labels.refresh();
        verify(sender).spawnText(same(viewer), eq(55), any(), any(), eq(request(64, 30, NamedTextColor.YELLOW)),
                anyInt(), anyFloat(), anyFloat(), any());
        verify(sender).spawnText(same(guest), eq(55), any(), any(), eq(request(64, 0, NamedTextColor.RED)),
                anyInt(), anyFloat(), anyFloat(), any());
        verify(bag).getStorageContents();
        verify(empty).getStorageContents();
        verify(inventory, never()).getStorageContents();
        verify(renamed, never()).isSimilar(any());
        when(renamed.getAmount()).thenReturn(47);
        labels.refresh();
        verify(sender).updateText(viewer, 55, request(64, 64, NamedTextColor.GREEN));
        verify(sender, never()).updateText(same(guest), anyInt(), any());
        assertTrue(plugin.onCommand(owner, command, "lv", new String[]{"present", "999999999"}));
        labels.refresh();
        verify(sender).updateText(viewer, 55, request(999999999, 64, NamedTextColor.YELLOW));
        present();
        labels.refresh();
        verify(sender).updateText(viewer, 55, Component.empty().append(Component.text("Gift")));
        verify(copy).computeTooltipLines(any(), same(viewer));
        verify(renamed, never()).setAmount(anyInt());
        verify(offhand, never()).setAmount(anyInt());
        verify(viewer, never()).sendMessage(any(Component.class));
    }

    @Test
    void requiresExplicitConsentAndSneakingAndOnlySendsTooltipTextToTheViewer() {
        labels.refresh();
        verify(owner, never()).getInventory();
        present();
        verify(owner).sendMessage(argThat((Component text) -> text.children().stream()
                .anyMatch(part -> ClickEvent.runCommand("/lv present stop").equals(part.clickEvent()))));
        when(viewer.isSneaking()).thenReturn(false, true);
        labels.refresh();
        verifyNoInteractions(sender);
        labels.refresh();
        labels.refresh();
        verify(sender).spawnText(same(viewer), eq(55), any(), eq(new Location(world, 4, 66.25, 6)),
                eq(Component.empty().append(Component.text("Gift"))), anyInt(), anyFloat(), anyFloat(), any());
        verify(sender).nextEntityId();
        verifyNoMoreInteractions(sender);
        verify(copy).computeTooltipLines(any(), same(viewer));
        verify(held, never()).computeTooltipLines(any(), any());
        verify(inventory, never()).getContents();
        verify(viewer, never()).getInventory();
        verify(viewer, never()).sendMessage(any(Component.class));
        assertTrue(plugin.onCommand(owner, command, "lv", new String[]{"present", "STOP"}));
        labels.refresh();
        verify(sender).destroy(viewer, 55);
    }

    @Test
    void statusReportsOnlyTheOwnersCurrentOfferWithoutRestartingTheTimer() {
        var wood = mock(Material.class);
        when(wood.translationKey()).thenReturn("block.minecraft.oak_log");
        when(copy.getType()).thenReturn(wood);
        when(inventory.getHeldItemSlot()).thenReturn(4);
        assertTrue(plugin.onCommand(owner, command, "lv", new String[]{"present", "64"}));
        verify(owner).sendMessage(argThat((Component text) -> text.children().stream()
                .anyMatch(part -> ClickEvent.runCommand("/lv present status").equals(part.clickEvent()))));
        var offer = labels.presentations.offer(owner, viewer);
        for (int i = 0; i < 190; i++) labels.presentations.refresh();
        String[] args = {"present", "STATUS"};
        assertTrue(plugin.onCommand(owner, command, "lumiview", args));
        var plain = PlainTextComponentSerializer.plainText();
        verify(owner).sendMessage(argThat((Component text) -> plain.serialize(text).equals(
                "Presenting · 1s left [Refresh] [Stop]\nHotbar 5 · block.minecraft.oak_log × 3\nRequested × 64")
                && text.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList()
                        .equals(List.of(ClickEvent.runCommand("/lumiview present status"),
                                ClickEvent.runCommand("/lumiview present stop")))));
        assertSame(offer, labels.presentations.offer(owner, viewer));
        assertTrue(plugin.onCommand(viewer, command, "lv", args));
        verify(viewer).sendMessage(Component.text("No active item presentation.", NamedTextColor.GRAY));
        verify(viewer, never()).getInventory();
        for (int i = 0; i < 10; i++) labels.presentations.refresh();
        assertTrue(plugin.onCommand(owner, command, "lv", args));
        verify(owner).sendMessage(Component.text("No active item presentation.", NamedTextColor.GRAY));
        assertNull(labels.presentations.offer(owner, viewer));
        verify(held).clone();
        verify(inventory, never()).getStorageContents();
        verify(copy, never()).computeTooltipLines(any(), any());
        verifyNoInteractions(sender);
    }

    @Test
    void statusRechecksTheHandBeforeTheNextRefreshAndNeverPresentsAReplacement() {
        var type = mock(Material.class);
        when(type.translationKey()).thenReturn("item.minecraft.diamond");
        when(copy.getType()).thenReturn(type);
        present();
        var plain = PlainTextComponentSerializer.plainText();
        String[] args = {"present", "status"};
        plugin.onCommand(owner, command, "lv", args);
        verify(owner).sendMessage(argThat((Component text) -> plain.serialize(text).equals(
                "Presenting · 20s left [Refresh] [Stop]\nHotbar 1 · item.minecraft.diamond × 3")));
        when(held.getAmount()).thenReturn(2);
        plugin.onCommand(owner, command, "lv", args);
        when(held.getAmount()).thenReturn(3);
        plugin.onCommand(owner, command, "lv", args);
        verify(owner, times(2)).sendMessage(Component.text("No active item presentation.", NamedTextColor.GRAY));
        assertNull(labels.presentations.offer(owner, viewer));
        verify(held).clone();
    }

    @Test
    void invalidArgumentsEmptyHandsHiddenTooltipsAndDisabledServersNeverStartSharing() {
        assertTrue(plugin.onCommand(owner, command, "lv", new String[]{"present", "drops"}));
        config.set("item-presentations", false);
        present();
        verify(owner, never()).getInventory();
        config.set("item-presentations", true);
        when(held.isEmpty()).thenReturn(true, false);
        present();
        components.when(() -> ItemComponents.hidesName(held)).thenReturn(true);
        present();
        labels.refresh();
        verify(held, never()).clone();
        verifyNoInteractions(sender);
    }

    @Test
    void afterAHideTheViewerMustLookAgainAndAnOptedOutOwnerCannotPresent() {
        present();
        labels.refresh();
        HologramGroup.HOVER.setHidden(viewer, true);
        labels.refresh();
        verify(sender).destroy(viewer, 55);
        HologramGroup.HOVER.setHidden(owner, true);
        present();
        HologramGroup.HOVER.setHidden(viewer, false);
        labels.refresh();
        assertNull(labels.presentations.offer(owner, viewer));
        verify(sender).nextEntityId();
    }

    @ParameterizedTest
    @ValueSource(strings = {"hover", "activity", "all", "drops", "animations"})
    void turningDisplaysBackOnBeforeRefreshCannotRestorePreviousOffers(String group) {
        when(owner.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        present();
        for (String action : List.of("status", "toggle", "show")) {
            String[] args = group.equals("all") ? new String[]{action} : new String[]{action, group};
            assertTrue(plugin.onCommand(owner, command, "lv", args));
        }
        assertTrue(HologramGroup.HOVER.visibleTo(owner));
        assertTrue(HologramGroup.ACTIVITY.visibleTo(owner));
        boolean endPresentation = group.equals("hover") || group.equals("all");
        var offer = labels.presentations.offer(owner, viewer);
        if (endPresentation) assertNull(offer);
        else assertSame(copy, offer.sample());
        if (group.equals("activity") || group.equals("all")) {
            verify(markers).clear(owner);
            verify(activity).clear(owner);
            verify(animals).clear(owner);
        } else if (group.equals("animations")) {
            verify(activity).clearAnimations(owner);
            verifyNoMoreInteractions(activity);
            verifyNoInteractions(markers, animals);
        } else {
            verifyNoInteractions(markers, activity, animals);
        }
    }

    @Test
    void expiresInTwentySecondsWithoutNeedingAViewer() {
        present();
        for (int i = 0; i < 199; i++) labels.presentations.refresh();
        assertSame(copy, labels.presentations.offer(owner, viewer).sample());
        labels.refresh();
        assertNull(labels.presentations.offer(owner, viewer));
        verifyNoInteractions(sender);
    }

    @ParameterizedTest
    @ValueSource(strings = {"wall", "chunk", "tracking", "vanished", "hidden-viewer", "viewer-opt-out"})
    void inaccessibleViewersGetNothing(String reason) {
        present();
        switch (reason) {
            case "wall" -> when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false), any()))
                    .thenReturn(new RayTraceResult(new Vector(4, 65, 4)));
            case "chunk" -> when(viewer.isChunkSent(0L)).thenReturn(false);
            case "tracking" -> when(owner.isTrackedBy(viewer)).thenReturn(false);
            case "vanished" -> when(viewer.canSee((Entity) owner)).thenReturn(false);
            case "hidden-viewer" -> when(owner.canSee(viewer)).thenReturn(false);
            case "viewer-opt-out" -> HologramGroup.HOVER.setHidden(viewer, true);
        }
        labels.refresh();
        verify(copy, never()).computeTooltipLines(any(), any());
        verifyNoInteractions(sender);
    }

    @ParameterizedTest
    @ValueSource(strings = {"slot", "switched-back", "item", "amount", "world", "death", "invisible", "hidden",
            "quit", "disconnected", "spectator", "disable"})
    void endsWithoutEverShowingAReplacementItem(String reason) {
        present();
        labels.refresh();
        var other = mock(ItemStack.class);
        when(other.getAmount()).thenReturn(3);
        switch (reason) {
            case "slot" -> when(inventory.getHeldItemSlot()).thenReturn(1);
            case "switched-back" -> labels.onSlotChange(new PlayerItemHeldEvent(owner, 0, 1));
            case "item" -> when(inventory.getItemInMainHand()).thenReturn(other);
            case "amount" -> when(held.getAmount()).thenReturn(2);
            case "world" -> labels.changeWorld(new PlayerChangedWorldEvent(owner, world));
            case "death" -> {
                var event = mock(PlayerDeathEvent.class);
                when(event.getEntity()).thenReturn(owner);
                labels.onDeath(event);
            }
            case "invisible" -> when(owner.isInvisible()).thenReturn(true);
            case "hidden" -> HologramGroup.GLOBAL.setHidden(owner, true);
            case "quit" -> {
                var event = mock(PlayerQuitEvent.class);
                when(event.getPlayer()).thenReturn(owner);
                labels.quit(event);
            }
            case "disconnected" -> bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(null);
            case "spectator" -> when(owner.getGameMode()).thenReturn(GameMode.SPECTATOR);
            case "disable" -> bukkit.when(() -> Bukkit.getPlayer(viewer.getUniqueId())).thenReturn(viewer);
        }
        if (reason.equals("disable")) labels.disable();
        labels.refresh();
        assertNull(labels.presentations.offer(owner, viewer));
        verify(sender).destroy(viewer, 55);
        verify(sender, never()).updateText(any(), anyInt(), any());
        verify(other, never()).computeTooltipLines(any(), any());
    }
}
