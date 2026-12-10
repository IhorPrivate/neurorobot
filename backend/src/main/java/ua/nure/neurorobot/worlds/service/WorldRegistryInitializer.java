package ua.nure.neurorobot.worlds.service;

import java.util.Comparator;
import java.util.List;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;

/**
 * Installs every {@link WorldAdapter} bean into the registry once all singletons exist, before the web server starts.
 * A refusal ({@link IllegalStateException}, {@link IllegalArgumentException}) stops the application.
 */
@Component
public class WorldRegistryInitializer implements SmartInitializingSingleton {

    private final List<WorldAdapter> adapters;
    private final WorldRegistry registry;

    /**
     * @param adapters every adapter bean
     * @param registry registry to install them into
     */
    public WorldRegistryInitializer(List<WorldAdapter> adapters, WorldRegistry registry) {
        this.adapters = adapters;
        this.registry = registry;
    }

    @Override
    public void afterSingletonsInstantiated() {
        adapters.stream()
                .sorted(Comparator.comparing((WorldAdapter a) -> a.manifest().key()).thenComparing(a -> a.manifest().version()))
                .forEach(registry::register);
    }
}
