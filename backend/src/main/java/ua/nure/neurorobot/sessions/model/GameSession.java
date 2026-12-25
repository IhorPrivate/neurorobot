package ua.nure.neurorobot.sessions.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import tools.jackson.databind.JsonNode;
import ua.nure.neurorobot.sessions.dto.SessionStatus;

/**
 * One class meeting: world, life cycle, stage, pause, versions, screen token and the final table.
 * Table {@code game_sessions} of {@code V1__init.sql} and {@code V2__session_presentation.sql}; the mapping is proved by Hibernate {@code validate} at start-up.
 * Columns that the SQL fills by default ({@code now()}) are set by the owning service from the application clock.
 * Never leaves the service layer of this module. Owner: {@code feature/06-sessions}.
 */
@Entity
@Table(name = "game_sessions")
public class GameSession {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    /** Join code. */
    @Column(name = "code", nullable = false, length = 12)
    private String code;

    @Column(name = "admin_id", nullable = false)
    private UUID adminId;

    @Column(name = "world_key", nullable = false, length = 64)
    private String worldKey;

    @Column(name = "world_version", nullable = false, length = 32)
    private String worldVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private SessionStatus status = SessionStatus.LOBBY;

    /** 0 lobby; ACTIVE: the open level; FINISHED: the last level run plus one; CANCELLED: unchanged. */
    @Column(name = "current_stage", nullable = false)
    private int currentStage;

    @Column(name = "paused", nullable = false)
    private boolean paused;

    @Column(name = "pause_started_at")
    private Instant pauseStartedAt;

    @Column(name = "pause_total_ms", nullable = false)
    private long pauseTotalMs;

    @Column(name = "pause_message", length = 200)
    private String pauseMessage;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "settings", nullable = false)
    private JsonNode settings;

    /** 0 .. 2^53-1. */
    @Column(name = "session_seed", nullable = false)
    private long sessionSeed;

    @Column(name = "screen_token_hash", nullable = false, length = 64)
    private String screenTokenHash;

    @Column(name = "create_command_id", nullable = false)
    private UUID createCommandId;

    @Column(name = "state_version", nullable = false)
    private long stateVersion;

    @Column(name = "leaderboard_version", nullable = false, updatable = false)
    private long leaderboardVersion;

    /** JSON of the frozen LeaderboardView; only when FINISHED. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "final_leaderboard", updatable = false)
    private String finalLeaderboard;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    /** 0-based slide of the lesson presentation on the projector; null: no presentation. */
    @Column(name = "presentation_slide")
    private Integer presentationSlide;

    /** Own counter of the presentation, plus one per accepted presentation command. */
    @Column(name = "presentation_version", nullable = false)
    private long presentationVersion;

    /** Command id of the last accepted presentation command (its replay receipt). */
    @Column(name = "presentation_command_id")
    private UUID presentationCommandId;

    /** For JPA and for the owning service, which fills the fields through the setters. */
    public GameSession() {
    }

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public UUID getAdminId() {
        return adminId;
    }

    public void setAdminId(UUID adminId) {
        this.adminId = adminId;
    }

    public String getWorldKey() {
        return worldKey;
    }

    public void setWorldKey(String worldKey) {
        this.worldKey = worldKey;
    }

    public String getWorldVersion() {
        return worldVersion;
    }

    public void setWorldVersion(String worldVersion) {
        this.worldVersion = worldVersion;
    }

    public SessionStatus getStatus() {
        return status;
    }

    public void setStatus(SessionStatus status) {
        this.status = status;
    }

    public int getCurrentStage() {
        return currentStage;
    }

    public void setCurrentStage(int currentStage) {
        this.currentStage = currentStage;
    }

    public boolean isPaused() {
        return paused;
    }

    public void setPaused(boolean paused) {
        this.paused = paused;
    }

    public Instant getPauseStartedAt() {
        return pauseStartedAt;
    }

    public void setPauseStartedAt(Instant pauseStartedAt) {
        this.pauseStartedAt = pauseStartedAt;
    }

    public long getPauseTotalMs() {
        return pauseTotalMs;
    }

    public void setPauseTotalMs(long pauseTotalMs) {
        this.pauseTotalMs = pauseTotalMs;
    }

    public String getPauseMessage() {
        return pauseMessage;
    }

    public void setPauseMessage(String pauseMessage) {
        this.pauseMessage = pauseMessage;
    }

    public JsonNode getSettings() {
        return settings;
    }

    public void setSettings(JsonNode settings) {
        this.settings = settings;
    }

    public long getSessionSeed() {
        return sessionSeed;
    }

    public void setSessionSeed(long sessionSeed) {
        this.sessionSeed = sessionSeed;
    }

    public String getScreenTokenHash() {
        return screenTokenHash;
    }

    public void setScreenTokenHash(String screenTokenHash) {
        this.screenTokenHash = screenTokenHash;
    }

    public UUID getCreateCommandId() {
        return createCommandId;
    }

    public void setCreateCommandId(UUID createCommandId) {
        this.createCommandId = createCommandId;
    }

    public long getStateVersion() {
        return stateVersion;
    }

    public void setStateVersion(long stateVersion) {
        this.stateVersion = stateVersion;
    }

    public long getLeaderboardVersion() {
        return leaderboardVersion;
    }

    public void setLeaderboardVersion(long leaderboardVersion) {
        this.leaderboardVersion = leaderboardVersion;
    }

    public String getFinalLeaderboard() {
        return finalLeaderboard;
    }

    public void setFinalLeaderboard(String finalLeaderboard) {
        this.finalLeaderboard = finalLeaderboard;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }

    public void setEndedAt(Instant endedAt) {
        this.endedAt = endedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public Integer getPresentationSlide() {
        return presentationSlide;
    }

    public void setPresentationSlide(Integer presentationSlide) {
        this.presentationSlide = presentationSlide;
    }

    public long getPresentationVersion() {
        return presentationVersion;
    }

    public void setPresentationVersion(long presentationVersion) {
        this.presentationVersion = presentationVersion;
    }

    public UUID getPresentationCommandId() {
        return presentationCommandId;
    }

    public void setPresentationCommandId(UUID presentationCommandId) {
        this.presentationCommandId = presentationCommandId;
    }
}
