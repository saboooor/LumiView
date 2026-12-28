package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerFishEvent.State;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class FishingHintsTest extends ItemComponentFixture {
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
    void anOffhandClockDistinguishesWaitingApproachAndTheGapBetweenTimers() {
        var rod = floatingRod();
        when(hook.getTimeUntilBite()).thenReturn(0, 29, 1, 0);
        when(hook.getWaitTime()).thenReturn(314, 0);
        var tool = new FishingSpot(true);
        for (int i = 0; i < 4; i++) tool.inspect(angler, rod);
        verify(angler).sendActionBar(Component.text("Waiting for fish", NamedTextColor.AQUA)
                .append(Component.text(" · 15.7s base", NamedTextColor.WHITE)));
        verify(angler).sendActionBar(Component.text("Fish approaching", NamedTextColor.GREEN)
                .append(Component.text(" · 1.5s base", NamedTextColor.WHITE)));
        verify(angler).sendActionBar(Component.text("Fish approaching", NamedTextColor.GREEN)
                .append(Component.text(" · 0.1s base", NamedTextColor.WHITE)));
        verify(angler).sendActionBar(Component.text("Watch the bobber", NamedTextColor.AQUA));
        verify(hook, times(2)).getWaitTime();
        verify(hook, never()).isInOpenWater();
        verify(hook, never()).retrieve(any());
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }

    private ItemStack floatingRod() {
        var rod = mock(ItemStack.class);
        var clock = mock(ItemStack.class);
        var inventory = mock(PlayerInventory.class);
        when(angler.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(clock);
        when(clock.getType()).thenReturn(Material.CLOCK);
        when(rod.getType()).thenReturn(Material.FISHING_ROD);
        when(angler.getFishHook()).thenReturn(hook);
        when(angler.getWorld()).thenReturn(world);
        when(hook.isValid()).thenReturn(true);
        when(hook.getState()).thenReturn(FishHook.HookState.BOBBING);
        when(world.isChunkLoaded(-1, 1)).thenReturn(true);
        return rod;
    }

    @ParameterizedTest
    @CsvSource({"true,14,true", "true,15,false", "false,0,false"})
    void coverIsMeasuredOneBlockAboveTheHookWhenEnabled(boolean sky, int light, boolean warned) {
        var rod = floatingRod();
        var above = mock(Block.class);
        when(world.getMaxHeight()).thenReturn(320);
        when(world.getBlockAt(-3, 63, 17)).thenReturn(above);
        when(above.getLightFromSky()).thenReturn((byte) light);
        when(hook.isSkyInfluenced()).thenReturn(sky);
        when(hook.getWaitTime()).thenReturn(60);
        new FishingSpot(true).inspect(angler, rod);
        var message = Component.text("Waiting for fish", NamedTextColor.AQUA)
                .append(Component.text(" · 3.0s base", NamedTextColor.WHITE));
        verify(angler).sendActionBar(warned ? message.append(Component.text(" · Covered, slower", NamedTextColor.YELLOW)) : message);
        verify(above, times(sky ? 1 : 0)).getLightFromSky();
    }

    @ParameterizedTest
    @ValueSource(strings = {"rod", "clock", "unloaded", "unsent", "disabled", "hidden", "uncast"})
    void noTimerForInvalidToolsOrUnavailableHook(String reason) {
        var rod = floatingRod();
        var clock = angler.getInventory().getItemInOffHand();
        switch (reason) {
            case "rod" -> components.when(() -> ItemComponents.hidesName(rod)).thenReturn(true);
            case "clock" -> components.when(() -> ItemComponents.hidesName(clock)).thenReturn(true);
            case "unloaded" -> when(world.isChunkLoaded(-1, 1)).thenReturn(false);
            case "unsent" -> when(angler.isChunkSent(chunk)).thenReturn(false);
            case "hidden" -> when(angler.canSee(hook)).thenReturn(false);
            case "uncast" -> when(angler.getFishHook()).thenReturn(null);
        }
        new FishingSpot(!reason.equals("disabled")).inspect(angler, rod);
        verify(hook, never()).getTimeUntilBite();
        verify(hook, never()).getWaitTime();
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }

    @Test
    void checkTheCurrentSpotWithoutReelingOrLookingAtLootTimers() {
        var rod = mock(ItemStack.class);
        when(rod.getType()).thenReturn(Material.FISHING_ROD);
        when(angler.getFishHook()).thenReturn(hook);
        when(angler.getWorld()).thenReturn(world);
        when(angler.isChunkSent(anyLong())).thenReturn(true);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        when(hook.isValid()).thenReturn(true);
        when(hook.getState()).thenReturn(FishHook.HookState.BOBBING);
        when(hook.isInOpenWater()).thenReturn(true, false);
        var bag = mock(PlayerInventory.class);
        var empty = mock(ItemStack.class);
        when(angler.getInventory()).thenReturn(bag);
        when(bag.getItemInOffHand()).thenReturn(empty);
        when(empty.getType()).thenReturn(Material.AIR);
        var tool = new FishingSpot(true);
        tool.inspect(angler, rod);
        tool.inspect(angler, rod);
        verify(angler).sendActionBar(Component.text("Open water · Treasure possible", NamedTextColor.GREEN));
        verify(angler).sendActionBar(Component.text("Not open water · Check the 5×5 area", NamedTextColor.GOLD));
        for (Color color : new Color[]{Color.LIME, Color.ORANGE}) {
            verify(angler, times(20)).spawnParticle(eq(Particle.DUST), any(Location.class), eq(1), eq(0d),
                    eq(0d), eq(0d), eq(0d), argThat((Particle.DustOptions dust) -> dust.getColor().equals(color)));
        }
        verify(hook, never()).getTimeUntilBite();
        verify(hook, never()).getWaitTime();
        verify(hook, never()).retrieve(any());
        verify(rod, never()).setAmount(anyInt());
        verifyNoInteractions(sender);
    }

    @ParameterizedTest
    @ValueSource(strings = {"not a rod", "uncast", "in flight", "entity", "invalid", "invisible", "untracked", "hidden",
            "different world", "missing column", "unsent diagonal"})
    void onlyCheckWaterForATrackedBobbingHookWithAllFourColumnsAvailable(String reason) {
        var rod = mock(ItemStack.class);
        when(rod.getType()).thenReturn(reason.equals("not a rod") ? Material.STICK : Material.FISHING_ROD);
        when(angler.getFishHook()).thenReturn(reason.equals("uncast") ? null : hook);
        when(angler.getWorld()).thenReturn(reason.equals("different world") ? mock(World.class) : world);
        when(angler.isChunkSent(anyLong())).thenReturn(true);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        when(hook.isValid()).thenReturn(!reason.equals("invalid"));
        when(hook.isInvisible()).thenReturn(reason.equals("invisible"));
        when(hook.isTrackedBy(angler)).thenReturn(!reason.equals("untracked"));
        when(angler.canSee(hook)).thenReturn(!reason.equals("hidden"));
        when(hook.getState()).thenReturn(switch (reason) {
            case "in flight" -> FishHook.HookState.UNHOOKED;
            case "entity" -> FishHook.HookState.HOOKED_ENTITY;
            default -> FishHook.HookState.BOBBING;
        });
        point.setX(-.25);
        if (reason.equals("missing column")) when(world.isChunkLoaded(-1, 0)).thenReturn(false);
        if (reason.equals("unsent diagonal")) when(angler.isChunkSent(Chunk.getChunkKey(0, 0))).thenReturn(false);
        new FishingSpot(false).inspect(angler, rod);
        verify(hook, never()).isInOpenWater();
        verify(angler, never()).sendActionBar(any(Component.class));
        if (reason.equals("not a rod")) verify(angler, never()).getFishHook();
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
