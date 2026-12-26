package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ActivitySettingsTest {
    @ParameterizedTest
    @CsvSource({"true,true", "true,false", "false,true", "false,false"})
    void checksOnlyEnabledEventsAndDefaultsToBoth(boolean clicks, boolean transfers) {
        var config = new YamlConfiguration();
        if (!clicks) config.set("inventory-animations", false);
        if (!transfers) config.set("transfer-labels", false);
        LumiViewPlugin plugin = mock(LumiViewPlugin.class);
        when(plugin.getConfig()).thenReturn(config);
        var sender = mock(PacketHolograms.Sender.class);
        var activity = new ActivityLabels(plugin, sender);
        var click = mock(InventoryClickEvent.class);
        var transfer = mock(InventoryMoveItemEvent.class);
        var empty = mock(ItemStack.class);
        when(empty.isEmpty()).thenReturn(true);
        when(transfer.getItem()).thenReturn(empty);

        activity.onInventoryClick(click);
        activity.onMove(transfer);
        verify(click, clicks ? times(1) : never()).getWhoClicked();
        verify(transfer, transfers ? times(1) : never()).getItem();
        verifyNoInteractions(sender);
    }
}
