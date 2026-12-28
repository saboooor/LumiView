package io.github.saboooor.lumiview;

import static org.mockito.Mockito.mockStatic;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.MockedStatic;

/** Keep registry-dependent Paper component types out of unit tests that have no running server. */
abstract class ItemComponentFixture {
    MockedStatic<ItemComponents> components;

    @BeforeEach
    final void mockItemComponents() {
        components = mockStatic(ItemComponents.class);
    }

    @AfterEach
    final void closeItemComponents() {
        components.close();
    }
}
