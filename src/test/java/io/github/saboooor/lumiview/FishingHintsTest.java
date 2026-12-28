package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerFishEvent.State;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

class FishingHintsTest {
    private final MockedStatic<ItemComponents> components = mockStatic(ItemComponents.class);

    @AfterEach
    void closeRegistry() { components.close(); }

    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
    private final ActivityLabels labels = new ActivityLabels(null, sender);
    private final Player angler = mock(Player.class);
    private final UUID id = UUID.randomUUID();
    private final FishHook hook = mock(FishHook.class);
    private final PlayerFishEvent event = mock(PlayerFishEvent.class);
    private final World world = mock(World.class);
    private final Location point = new Location(world, -2.5, 62, 17);
    private final long chunk = Chunk.getChunkKey(-1, 1);

    @BeforeEach
    void setup() {
        when(event.getPlayer()).thenReturn(angler);
        when(event.getHook()).thenReturn(hook);
        when(event.getState()).thenReturn(State.BITE);
        when(hook.getUniqueId()).thenReturn(UUID.randomUUID());
        when(hook.getLocation()).thenAnswer(call -> point.clone());
        when(hook.isTrackedBy(angler)).thenReturn(true);
        when(angler.getUniqueId()).thenReturn(id);
        when(angler.isChunkSent(chunk)).thenReturn(true);
        when(angler.canSee(hook)).thenReturn(true);
        when(sender.nextEntityId()).thenReturn(87, 88);
    }

    @Test
    void showsOnlyTheAnglerAndExpiresAfterTwentyTicks() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(angler);
            labels.onFish(event);
            verify(sender).spawnText(same(angler), eq(87), any(), eq(point.clone().add(0, .55, 0)),
                    eq(Component.text("Bite!", NamedTextColor.GOLD)), anyInt(), anyFloat(), anyFloat(),
                    eq(Display.Billboard.CENTER));
            verify(world, never()).getPlayers();
            for (int i = 0; i < 9; i++) labels.refresh();
            verify(sender, never()).destroy(any(), anyInt());
            labels.refresh();
            labels.disable();
            verify(sender).destroy(angler, 87);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 4})
    void aSuccessfulCatchReplacesTheBiteWithPrivateLootAndPositiveXp(int xp) {
        Item caught = mock(Item.class);
        ItemStack stack = mock(ItemStack.class);
        Component name = Component.text("Old boot", NamedTextColor.AQUA);
        when(event.getCaught()).thenReturn(caught);
        when(event.getExpToDrop()).thenReturn(xp);
        when(angler.canSee(caught)).thenReturn(true);
        when(caught.getItemStack()).thenReturn(stack);
        when(stack.effectiveName()).thenReturn(name);
        when(stack.getAmount()).thenReturn(2);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(angler);
            labels.onFish(event);
            when(event.getState()).thenReturn(State.CAUGHT_FISH);
            labels.onFish(event);
            Component expected = name.append(Component.text(" × 2", NamedTextColor.GRAY));
            if (xp > 0) expected = expected.append(Component.text(" · +4 XP", NamedTextColor.GREEN));
            var packets = inOrder(sender);
            packets.verify(sender).destroy(angler, 87);
            packets.verify(sender).spawnText(same(angler), eq(88), any(), eq(point.clone().add(0, .55, 0)),
                    eq(expected), anyInt(), anyFloat(), anyFloat(), eq(Display.Billboard.CENTER));
            verify(caught, never()).isTrackedBy(any());
            verify(stack, never()).setAmount(anyInt());
            verify(event, never()).setExpToDrop(anyInt());
            verify(world, never()).getPlayers();
            for (int i = 0; i < 14; i++) labels.refresh();
            verify(sender, never()).destroy(angler, 88);
            labels.refresh();
            verify(sender).destroy(angler, 88);
        }
    }

    @Test
    void catchHintsRespectHiddenLootUnsentChunksAndTheServerSetting() {
        Item caught = mock(Item.class);
        ItemStack stack = mock(ItemStack.class);
        when(event.getCaught()).thenReturn(caught);
        when(event.getState()).thenReturn(State.CAUGHT_FISH);
        when(caught.getItemStack()).thenReturn(stack);
        when(angler.isChunkSent(chunk)).thenReturn(false, true);
        when(angler.canSee(caught)).thenReturn(false, true);
        when(caught.isInvisible()).thenReturn(true, false);
        components.when(() -> ItemComponents.hidesName(stack)).thenReturn(true, false);
        for (int i = 0; i < 3; i++) labels.onFish(event);
        verify(caught, never()).getItemStack();
        labels.onFish(event);
        components.verify(() -> ItemComponents.hidesName(stack));
        verify(stack, never()).getItemMeta();
        var config = new YamlConfiguration();
        config.set("fishing-hints", false);
        var plugin = mock(LumiViewPlugin.class);
        when(plugin.getConfig()).thenReturn(config);
        new ActivityLabels(plugin, sender).onFish(event);
        verify(stack, never()).effectiveName();
        verifyNoInteractions(sender);
    }

    @ParameterizedTest
    @EnumSource(value = State.class, names = {"CAUGHT_FISH", "REEL_IN", "FAILED_ATTEMPT", "CAUGHT_ENTITY"})
    void clearsImmediatelyWhenFishingEnds(State state) {
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(angler);
            labels.onFish(event);
            when(event.getState()).thenReturn(state);
            labels.onFish(event);
            verify(sender).destroy(angler, 87);
            verify(sender).nextEntityId();
        }
    }

    @ParameterizedTest
    @EnumSource(value = HologramGroup.class, names = {"GLOBAL", "ACTIVITY"})
    void aDifferentHookCannotDismissTheCueAndHidingClearsIt(HologramGroup group) {
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(angler);
            labels.onFish(event);
            when(event.getState()).thenReturn(State.REEL_IN);
            when(hook.getUniqueId()).thenReturn(UUID.randomUUID());
            labels.onFish(event);
            verify(sender, never()).destroy(any(), anyInt());
            group.setHidden(angler, true);
            labels.refresh();
            verify(sender).destroy(angler, 87);
            when(event.getState()).thenReturn(State.BITE);
            labels.onFish(event);
            verify(sender).nextEntityId();
        } finally {
            group.setHidden(angler, false);
        }
    }

    @Test
    void skipsEarlyEventsHiddenHooksUnsentChunksAndDisabledHints() {
        when(event.getState()).thenReturn(State.LURED, State.BITE);
        when(hook.isInvisible()).thenReturn(true, false);
        when(hook.isTrackedBy(angler)).thenReturn(false, true);
        when(angler.canSee(hook)).thenReturn(false, true);
        when(angler.isChunkSent(chunk)).thenReturn(false, true);
        for (int i = 0; i < 5; i++) labels.onFish(event);
        var config = new YamlConfiguration();
        config.set("fishing-hints", false);
        var plugin = mock(LumiViewPlugin.class);
        when(plugin.getConfig()).thenReturn(config);
        new ActivityLabels(plugin, sender).onFish(event);
        verifyNoInteractions(sender);
    }

    @Test
    void repeatedBitesReplaceTheCueAndDisableDestroysTheLastOne() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(angler);
            labels.onFish(event);
            labels.onFish(event);
            verify(sender).destroy(angler, 87);
            labels.disable();
            verify(sender).destroy(angler, 88);
        }
    }
}
