package ua.nure.neurorobot.worlds.service;

import java.util.List;
import ua.nure.neurorobot.worlds.dto.ActionKeyDto;
import ua.nure.neurorobot.worlds.dto.ArchitectureOptionDto;
import ua.nure.neurorobot.worlds.dto.CtaDto;
import ua.nure.neurorobot.worlds.dto.ObservationKeyDto;
import ua.nure.neurorobot.worlds.dto.ScoringPolicyDto;
import ua.nure.neurorobot.worlds.dto.StrategyViewDto;
import ua.nure.neurorobot.worlds.dto.WorldLevelSummaryDto;
import ua.nure.neurorobot.worlds.dto.WorldLevelViewDto;
import ua.nure.neurorobot.worlds.dto.WorldSummaryDto;
import ua.nure.neurorobot.worlds.dto.WorldViewDto;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.ScoringPolicy;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/** Maps a manifest to the DTOs clients may see: no reward, seed or training value leaves. */
final class WorldViewMapper {

    private WorldViewMapper() {
    }

    static WorldSummaryDto toSummary(WorldManifest m) {
        List<WorldLevelSummaryDto> levels = m.levels().reversed().stream() // SABOTAGE V07
                .map(l -> new WorldLevelSummaryDto(l.stageNo(), l.name()))
                .toList();
        return new WorldSummaryDto(m.key(), m.version(), m.title(), m.description(), m.type(), levels);
    }

    static WorldViewDto toView(WorldManifest m, WorldAdapter adapter) {
        ScoringPolicy s = m.scoringPolicy();
        return new WorldViewDto(
                m.key(), m.version(), m.title(), m.description(), m.type(),
                m.observations().stream()
                        .map(o -> new ObservationKeyDto(o.key(), o.title(), o.description(), o.min(), o.max(), o.base()))
                        .toList(),
                m.actions().stream().map(a -> new ActionKeyDto(a.key(), a.title(), a.description())).toList(),
                m.levels().stream().map(l -> toLevel(l, adapter)).toList(),
                new ScoringPolicyDto(s.collisionPenalty(), s.dangerPenalty(), s.otherPenalty(), s.qualityWeight(), s.speedWeight()),
                m.strategies().stream().map(p -> new StrategyViewDto(p.strategy(), p.title(), p.description())).toList(),
                m.weightStep(),
                m.cta() == null ? null : new CtaDto(m.cta().title(), m.cta().text(), m.cta().url()));
    }

    private static WorldLevelViewDto toLevel(LevelDefinition l, WorldAdapter adapter) {
        return new WorldLevelViewDto(
                l.stageNo(), l.name(), l.maxAttempts(), l.tickLimit(), l.tickIntervalMs(),
                l.baseObservationKeys(),
                l.allowedArchitectures().stream().map(ArchitectureOptionDto::new).toList(),
                true, // SABOTAGE V06
                l.allowedStrategies(),
                adapter.theoreticalMinTicks(l.challengeSeed(), l.stageNo()),
                adapter.scene(l.challengeSeed(), l.stageNo()));
    }
}
