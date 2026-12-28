package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import java.util.List;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DisplayItemsTest {
    @Test
    void inspectOnlyVisibleFieldsAndResolveTheHiddenSetOnce() {
        var display = mock(TooltipDisplay.class);
        var visible = mock(DataComponentType.class);
        var hidden = mock(DataComponentType.class);
        when(display.hiddenComponents()).thenReturn(Set.of(hidden));
        assertFalse(ItemComponents.hides(null, hidden));
        assertTrue(ItemComponents.hides(display, visible, hidden));
        verify(display).hiddenComponents();
        assertTrue(ItemComponents.hides(display, hidden, visible));
        assertFalse(ItemComponents.hides(display, visible));
        when(display.hideTooltip()).thenReturn(true);
        assertTrue(ItemComponents.hides(display, visible));
        verify(display, times(3)).hiddenComponents();
    }

    @ParameterizedTest
    @ValueSource(strings = {"written_book_content", "writable_book_content", "container", "bundle_contents",
            "container_loot", "lodestone_tracker", "map_decorations", "lock", "entity_data", "bucket_entity_data",
            "block_entity_data", "bees", "sulfur_cube_content", "use_remainder", "charged_projectiles",
            "custom_name", "item_name", "lore"})
    void resetPrivateComponentsOnlyOnTheOutgoingCopy(String name) {
        var item = mock(ItemStack.class);
        var copy = mock(ItemStack.class);
        boolean conditional = List.of("custom_name", "item_name", "lore").contains(name);
        assertEquals(!conditional, ItemComponents.PRIVATE_KEYS.contains(name));
        assertTrue(ItemComponents.PRIVATE_KEYS.contains("custom_data"));
        var sensitive = mock(DataComponentType.class, name);
        var pluginData = mock(DataComponentType.class, "custom_data");
        when(item.hasData(any())).thenReturn(true);
        when(item.isDataOverridden(any())).thenReturn(true);
        when(item.clone()).thenReturn(copy);
        try (var registry = mockStatic(ItemComponents.class)) {
            registry.when(() -> ItemComponents.privateTypes(item)).thenReturn(List.of(sensitive, pluginData));
            assertSame(copy, PacketHolograms.modelItem(item));
        }
        verify(item, never()).getDataTypes();
        verify(item).clone();
        verify(item, never()).resetData(any());
        verify(copy).resetData(sensitive);
        verify(copy).resetData(pluginData);
        verifyNoMoreInteractions(copy);
    }

    @Test
    void onlyAnOutgoingCrossbowCopyRestoresItsPublicChargeIcon() {
        var bow = mock(ItemStack.class);
        var model = mock(ItemStack.class);
        var payload = mock(DataComponentType.class);
        when(bow.getType()).thenReturn(Material.CROSSBOW);
        when(bow.clone()).thenReturn(model);
        when(bow.hasData(payload)).thenReturn(true);
        when(bow.isDataOverridden(payload)).thenReturn(true);
        try (var fields = mockStatic(ItemComponents.class)) {
            fields.when(() -> ItemComponents.privateTypes(bow)).thenReturn(List.of(payload));
            assertSame(model, PacketHolograms.modelItem(bow));
            fields.verify(() -> ItemComponents.restoreCharge(bow, model));
            when(bow.isDataOverridden(payload)).thenReturn(false);
            assertSame(bow, PacketHolograms.modelItem(bow));
            fields.verify(() -> ItemComponents.restoreCharge(bow, bow), never());
        }
        verify(model).resetData(payload);
        verify(bow, never()).resetData(any());
    }

    @Test
    void theChargeIconDependsOnlyOnRocketPresenceInAVisibleLoad() {
        var tipped = mock(ItemStack.class);
        var rocket = mock(ItemStack.class);
        when(tipped.getType()).thenReturn(Material.TIPPED_ARROW);
        when(rocket.getType()).thenReturn(Material.FIREWORK_ROCKET);
        assertNull(ItemComponents.chargeIcon(null));
        assertNull(ItemComponents.chargeIcon(List.of()));
        assertEquals(Material.ARROW, ItemComponents.chargeIcon(List.of(tipped, tipped, tipped)));
        assertEquals(Material.FIREWORK_ROCKET, ItemComponents.chargeIcon(List.of(tipped, rocket, tipped)));
        verify(tipped, never()).clone();
        verify(rocket, never()).clone();
    }

    @Test
    void unmodifiedDefaultsAndVisualOverridesNeedNoCopy() {
        var item = mock(ItemStack.class);
        for (var key : List.of("item_model", "custom_model_data", "dyed_color", "custom_name")) {
            assertFalse(ItemComponents.PRIVATE_KEYS.contains(key));
        }
        var contents = mock(DataComponentType.class);
        var removed = mock(DataComponentType.class);
        when(item.hasData(contents)).thenReturn(true);
        when(item.isDataOverridden(removed)).thenReturn(true);
        try (var registry = mockStatic(ItemComponents.class)) {
            registry.when(() -> ItemComponents.privateTypes(item)).thenReturn(List.of(contents, removed));
            assertSame(item, PacketHolograms.modelItem(item));
        }
        verify(item, never()).getDataTypes();
        verify(item, never()).isDataOverridden(removed);
        verify(item, never()).clone();
        verify(item, never()).resetData(any());
    }
}
