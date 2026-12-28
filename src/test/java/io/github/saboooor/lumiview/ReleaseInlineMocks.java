package io.github.saboooor.lumiview;

import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.mockito.Mockito;

/** Release cycles between mocked worlds, their spawn callbacks and the entities they return. */
public final class ReleaseInlineMocks implements AfterAllCallback {
    @Override
    public void afterAll(ExtensionContext context) {
        // Mockito clears the entire worker. A nested or parallel class may still need its mocks.
        if (context.getParent().flatMap(ExtensionContext::getTestClass).isPresent()
                || context.getConfigurationParameter("junit.jupiter.execution.parallel.enabled", Boolean::parseBoolean)
                        .orElse(false)) return;
        Mockito.framework().clearInlineMocks();
    }
}
