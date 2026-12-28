package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.datacomponent.DataComponentType;
import java.util.List;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DisplayItemsTest {
    @ParameterizedTest
    @ValueSource(strings = {"written_book_content", "writable_book_content", "container", "bundle_contents",
            "container_loot", "lodestone_tracker", "map_decorations", "lock", "entity_data", "bucket_entity_data",
            "block_entity_data", "bees"})
    void resetPrivateComponentsOnlyOnTheOutgoingCopy(String name) {
        var item = mock(ItemStack.class);
        var copy = mock(ItemStack.class);
        assertTrue(ItemComponents.PRIVATE_KEYS.containsAll(List.of(name, "custom_data")));
        var sensitive = mock(DataComponentType.class, name);
        var pluginData = mock(DataComponentType.class, "custom_data");
        when(item.hasData(any())).thenReturn(true);
        when(item.isDataOverridden(any())).thenReturn(true);
        when(item.clone()).thenReturn(copy);
        try (var registry = mockStatic(ItemComponents.class)) {
            registry.when(ItemComponents::privateTypes).thenReturn(List.of(sensitive, pluginData));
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
            registry.when(ItemComponents::privateTypes).thenReturn(List.of(contents, removed));
            assertSame(item, PacketHolograms.modelItem(item));
        }
        verify(item, never()).getDataTypes();
        verify(item, never()).isDataOverridden(removed);
        verify(item, never()).clone();
        verify(item, never()).resetData(any());
    }
}
