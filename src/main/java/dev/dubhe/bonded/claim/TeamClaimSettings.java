package dev.dubhe.bonded.claim;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Per-team claim protection settings, trusted players, and admin quota bonuses. */
public final class TeamClaimSettings {
    private AccessMode blockEditMode = AccessMode.TRUSTED;
    private AccessMode blockInteractMode = AccessMode.TRUSTED;
    private AccessMode entityInteractMode = AccessMode.TRUSTED;
    private AccessMode entityAttackMode = AccessMode.TRUSTED;
    private boolean allowExplosions = false;
    private boolean allowMobGriefing = false;
    private boolean allowFakePlayers = false;
    private boolean allowFakePlayersById = true;
    private boolean allowPvp = true;
    private final Set<UUID> trustedPlayers = new LinkedHashSet<>();
    private int extraClaimChunks = 0;
    private int extraForceLoadChunks = 0;

    public AccessMode getBlockEditMode() {
        return this.blockEditMode;
    }

    public void setBlockEditMode(AccessMode blockEditMode) {
        this.blockEditMode = Objects.requireNonNull(blockEditMode, "blockEditMode");
    }

    public AccessMode getBlockInteractMode() {
        return this.blockInteractMode;
    }

    public void setBlockInteractMode(AccessMode blockInteractMode) {
        this.blockInteractMode = Objects.requireNonNull(blockInteractMode, "blockInteractMode");
    }

    public AccessMode getEntityInteractMode() {
        return this.entityInteractMode;
    }

    public void setEntityInteractMode(AccessMode entityInteractMode) {
        this.entityInteractMode = Objects.requireNonNull(entityInteractMode, "entityInteractMode");
    }

    public AccessMode getEntityAttackMode() {
        return this.entityAttackMode;
    }

    public void setEntityAttackMode(AccessMode entityAttackMode) {
        this.entityAttackMode = Objects.requireNonNull(entityAttackMode, "entityAttackMode");
    }

    public boolean isAllowExplosions() {
        return this.allowExplosions;
    }

    public void setAllowExplosions(boolean allowExplosions) {
        this.allowExplosions = allowExplosions;
    }

    public boolean isAllowMobGriefing() {
        return this.allowMobGriefing;
    }

    public void setAllowMobGriefing(boolean allowMobGriefing) {
        this.allowMobGriefing = allowMobGriefing;
    }

    public boolean isAllowFakePlayers() {
        return this.allowFakePlayers;
    }

    public void setAllowFakePlayers(boolean allowFakePlayers) {
        this.allowFakePlayers = allowFakePlayers;
    }

    public boolean isAllowFakePlayersById() {
        return this.allowFakePlayersById;
    }

    public void setAllowFakePlayersById(boolean allowFakePlayersById) {
        this.allowFakePlayersById = allowFakePlayersById;
    }

    public boolean isAllowPvp() {
        return this.allowPvp;
    }

    public void setAllowPvp(boolean allowPvp) {
        this.allowPvp = allowPvp;
    }

    public Set<UUID> getTrustedPlayers() {
        return Collections.unmodifiableSet(this.trustedPlayers);
    }

    public boolean isTrusted(UUID playerId) {
        return this.trustedPlayers.contains(playerId);
    }

    public boolean addTrustedPlayer(UUID playerId) {
        return this.trustedPlayers.add(Objects.requireNonNull(playerId, "playerId"));
    }

    public boolean removeTrustedPlayer(UUID playerId) {
        return this.trustedPlayers.remove(playerId);
    }

    public int getExtraClaimChunks() {
        return this.extraClaimChunks;
    }

    public void setExtraClaimChunks(int extraClaimChunks) {
        this.extraClaimChunks = Math.max(0, extraClaimChunks);
    }

    public int getExtraForceLoadChunks() {
        return this.extraForceLoadChunks;
    }

    public void setExtraForceLoadChunks(int extraForceLoadChunks) {
        this.extraForceLoadChunks = Math.max(0, extraForceLoadChunks);
    }

    public TeamClaimSettings copy() {
        TeamClaimSettings copy = new TeamClaimSettings();
        copy.blockEditMode = this.blockEditMode;
        copy.blockInteractMode = this.blockInteractMode;
        copy.entityInteractMode = this.entityInteractMode;
        copy.entityAttackMode = this.entityAttackMode;
        copy.allowExplosions = this.allowExplosions;
        copy.allowMobGriefing = this.allowMobGriefing;
        copy.allowFakePlayers = this.allowFakePlayers;
        copy.allowFakePlayersById = this.allowFakePlayersById;
        copy.allowPvp = this.allowPvp;
        copy.trustedPlayers.addAll(this.trustedPlayers);
        copy.extraClaimChunks = this.extraClaimChunks;
        copy.extraForceLoadChunks = this.extraForceLoadChunks;
        return copy;
    }
}
