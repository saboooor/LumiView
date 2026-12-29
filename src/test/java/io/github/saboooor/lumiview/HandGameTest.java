package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.MockedStatic;
import org.mockito.MockitoAnnotations;
import org.mockito.Spy;

class HandGameTest {
    @Spy private final ActivityLabels labels = new ActivityLabels(null, mock(PacketHolograms.Sender.class));
    @InjectMocks private final LumiViewPlugin plugin = mock(LumiViewPlugin.class);
    private final Command command = mock(Command.class);
    private final YamlConfiguration config = new YamlConfiguration();
    private final World world = mock(World.class);
    private final Player first = player(), second = player(), third = player();
    private final PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();
    private MockedStatic<Sightline> aim;
    private AutoCloseable mocks;

    private Player player() {
        var player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getWorld()).thenReturn(world);
        when(player.isOnline()).thenReturn(true);
        return player;
    }

    @BeforeEach
    void setup() {
        mocks = MockitoAnnotations.openMocks(this);
        when(command.getName()).thenReturn("lumiview");
        when(plugin.getConfig()).thenReturn(config);
        doCallRealMethod().when(plugin).onCommand(any(), any(), anyString(), any());
        aim = mockStatic(Sightline.class);
        aim.when(() -> Sightline.visiblePlayer(any())).thenCallRealMethod();
        aim.when(() -> Sightline.sharingPartner(first)).thenReturn(second);
        aim.when(() -> Sightline.sharingPartner(second)).thenReturn(first);
        aim.when(() -> Sightline.sharingPartner(third)).thenReturn(first);
    }

    @AfterEach
    void cleanup() throws Exception {
        aim.close();
        mocks.close();
        HologramGroup.clear();
    }

    private Component play(Player player, String... args) {
        clearInvocations(player);
        assertTrue(plugin.onCommand(player, command, "lv", args));
        var message = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(message.capture());
        return message.getValue();
    }

    @Test
    void menuButtonsRunTheAliasAndOnlyRevealYourOwnChoice() {
        var menu = play(first, "play");
        var buttons = menu.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList();
        assertEquals(List.of(ClickEvent.runCommand("/lv play rock"), ClickEvent.runCommand("/lv play paper"),
                ClickEvent.runCommand("/lv play shears")), buttons);
        var receipt = play(first, "PLAY", "RoCk");
        assertTrue(receipt.children().stream().anyMatch(c -> ClickEvent.runCommand("/lv play stop").equals(c.clickEvent())));
        labels.handGame.refresh(100);
        assertTrue(plain.serialize(play(first, "play")).contains("You picked Rock · 10s left"));
        assertEquals(menu, play(second, "play", "paper", "extra"));
        assertEquals(menu, play(second, "play", "oops"));
        assertEquals(menu, play(second, "play"));
    }

    @ParameterizedTest
    @CsvSource({"rock,rock,Tie,Tie", "paper,paper,Tie,Tie", "shears,shears,Tie,Tie",
            "rock,shears,You won,You lost", "paper,rock,You won,You lost", "shears,paper,You won,You lost",
            "rock,paper,You lost,You won", "paper,shears,You lost,You won", "shears,rock,You lost,You won"})
    void onlyMutualChoicesRevealBothMovesAndThenReset(String mine, String theirs, String a, String b) {
        assertTrue(plain.serialize(play(first, "play", mine)).contains("Awaiting"));
        verify(second, never()).sendMessage(any(Component.class));
        clearInvocations(first);
        labels.handGame.refresh(298);
        assertTrue(plain.serialize(play(second, "play", theirs)).startsWith(b));
        verify(first).sendMessage(argThat((Component text) -> plain.serialize(text).startsWith(a)));
        verify(third, never()).sendMessage(any(Component.class));
        for (var player : List.of(first, second)) {
            verify(player, never()).getInventory();
            verify(player, never()).getName();
            assertFalse(plain.serialize(play(player, "play")).contains("You picked"));
        }
    }

    @Test
    void aNewPickExtendsOnlyItsOwnWindowAndFinishingClearsStaleThirdPartyChoices() {
        play(first, "play", "rock");
        labels.handGame.refresh(100);
        play(third, "play", "paper");
        play(first, "play", "shears");
        labels.handGame.refresh(300);
        assertTrue(plain.serialize(play(second, "play", "paper")).contains("You lost · You played Paper, they played Shears"));
        aim.when(() -> Sightline.sharingPartner(first)).thenReturn(third);
        assertTrue(plain.serialize(play(first, "play", "rock")).contains("Awaiting"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"timeout", "stop", "hide", "death", "quit", "world", "disable", "wrongPlayer", "lostSight"})
    void abandonedRoundsCannotComplete(String reason) {
        play(first, "play", "shears");
        switch (reason) {
            case "timeout" -> labels.handGame.refresh(300);
            case "stop" -> play(first, "play", "stop");
            case "hide" -> labels.clear(second);
            case "death" -> labels.clear(first);
            case "quit" -> labels.forgetViewer(first.getUniqueId());
            case "world" -> labels.forgetViewer(second.getUniqueId());
            case "disable" -> labels.disable();
            case "wrongPlayer" -> {
                aim.when(() -> Sightline.sharingPartner(first)).thenReturn(third);
                play(first, "play", "paper");
            }
            case "lostSight" -> {
                aim.when(() -> Sightline.sharingPartner(first)).thenReturn(null);
                assertTrue(plain.serialize(play(first, "play", "rock")).contains("No choice saved"));
            }
        }
        clearInvocations(first);
        assertTrue(plain.serialize(play(second, "play", "paper")).contains("Awaiting"));
        verify(first, never()).sendMessage(any(Component.class));
    }

    @Test
    void serverAndPlayerVisibilitySettingsGateBothEnds() {
        config.set("hand-games", false);
        assertTrue(plain.serialize(play(first, "play", "paper")).contains("disabled"));
        config.set("hand-games", true);
        HologramGroup.ACTIVITY.setHidden(first, true);
        assertTrue(plain.serialize(play(first, "play", "rock")).contains("need to be visible"));
        aim.verify(() -> Sightline.sharingPartner(first), never());
        assertTrue(plain.serialize(play(second, "play", "paper")).contains("No choice saved"));
        HologramGroup.ACTIVITY.setHidden(first, false);
        when(first.isInvisible()).thenReturn(true);
        assertTrue(plain.serialize(play(second, "play", "paper")).contains("No choice saved"));
        when(first.isInvisible()).thenReturn(false);
        assertTrue(plain.serialize(play(first, "play", "rock")).contains("Awaiting"));
    }
}
