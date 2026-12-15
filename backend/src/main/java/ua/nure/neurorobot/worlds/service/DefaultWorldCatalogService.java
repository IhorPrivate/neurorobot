package ua.nure.neurorobot.worlds.service;

import java.util.List;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.worlds.dto.WorldListResponse;
import ua.nure.neurorobot.worlds.dto.WorldSummaryDto;

/** Lists the active worlds for the teacher. */
@Service
public class DefaultWorldCatalogService implements WorldCatalogService {

    private static final int MAX_ITEMS = 50;

    private final WorldRegistry registry;

    /**
     * @param registry source of active manifests
     */
    public DefaultWorldCatalogService(WorldRegistry registry) {
        this.registry = registry;
    }

    @Override
    public WorldListResponse listWorlds() {
        List<WorldSummaryDto> items = registry.listActive().stream()
                .limit(MAX_ITEMS)
                .map(WorldViewMapper::toSummary)
                .toList();
        return new WorldListResponse(items);
    }
}
