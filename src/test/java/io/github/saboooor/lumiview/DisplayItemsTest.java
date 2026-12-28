package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.datacomponent.DataComponentType;
import java.util.Set;
import net.kyori.adventure.key.Key;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DisplayItemsTest {
    private static DataComponentType component(String name) {
        var type = mock(DataComponentType.class);
        when(type.key()).thenReturn(Key.key("minecraft", name));
        return type;
    }

    @ParameterizedTest
    @ValueSource(strings = {"written_book_content", "writable_book_content", "container", "bundle_contents",
            "container_loot", "lodestone_tracker", "map_decorations", "lock", "entity_data", "bucket_entity_data",
            "block_entity_data", "bees"})
    void resetPrivateComponentsOnlyOnTheOutgoingCopy(String name) {
        var item = mock(ItemStack.class);
        var copy = mock(ItemStack.class);
        var sensitive = component(name);
        var pluginData = component("custom_data");
        var visual = component("custom_model_data");
        when(item.getDataTypes()).thenReturn(Set.of(sensitive, pluginData, visual));
        when(item.isDataOverridden(any())).thenReturn(true);
        when(item.clone()).thenReturn(copy);
        assertSame(copy, PacketHolograms.modelItem(item));
        verify(item).clone();
        verify(item, never()).resetData(any());
        verify(copy).resetData(sensitive);
        verify(copy).resetData(pluginData);
        verifyNoMoreInteractions(copy);
    }

    @Test
    void unmodifiedDefaultsAndVisualOverridesNeedNoCopy() {
        var item = mock(ItemStack.class);
        var contents = component("container");
        var model = component("item_model");
        var color = component("dyed_color");
        var name = component("custom_name");
        when(item.getDataTypes()).thenReturn(Set.of(contents, model, color, name));
        when(item.isDataOverridden(model)).thenReturn(true);
        when(item.isDataOverridden(color)).thenReturn(true);
        when(item.isDataOverridden(name)).thenReturn(true);
        assertSame(item, PacketHolograms.modelItem(item));
        verify(item, never()).clone();
        verify(item, never()).resetData(any());
    }
}
