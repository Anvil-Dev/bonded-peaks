package dev.dubhe.bonded.claim;

import dev.dubhe.bonded.config.BondedPeaksConfig;
import dev.dubhe.bonded.config.BondedPeaksConfigs;
import dev.dubhe.bonded.team.Team;
import dev.dubhe.bonded.team.TeamManager;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.UUID;

/** Pure policy evaluator for claimed chunk protection checks. */
public final class ClaimProtectionEvaluator {
    public enum ProtectionAction {
        BLOCK_EDIT,
        BLOCK_INTERACT,
        ENTITY_INTERACT,
        ENTITY_ATTACK
    }

    private ClaimProtectionEvaluator() {
    }

    public static boolean canAct(
        ClaimManager claims,
        TeamManager teams,
        @Nullable ClaimedChunk claim,
        UUID actorId,
        boolean isFakePlayer,
        boolean isAdminBypass,
        ProtectionAction action
    ) {
        if (claim == null) {
            return true;
        }
        BondedPeaksConfig.Claim cfg = BondedPeaksConfigs.get().claim;
        if (!cfg.enableProtection) {
            return true;
        }
        boolean categoryEnabled = switch (action) {
            case BLOCK_EDIT -> cfg.protectBlockEdit;
            case BLOCK_INTERACT -> cfg.protectBlockInteract;
            case ENTITY_INTERACT, ENTITY_ATTACK -> cfg.protectEntityInteract;
        };
        if (!categoryEnabled) {
            return true;
        }
        if (isAdminBypass && cfg.allowAdminBypass) {
            return true;
        }
        Team team = teams.getTeamByKey(claim.teamKey()).orElse(null);
        if (team == null) {
            return true;
        }
        TeamClaimSettings settings = claims.getSettings(claim.teamKey());
        AccessMode mode = switch (action) {
            case BLOCK_EDIT -> settings.getBlockEditMode();
            case BLOCK_INTERACT -> settings.getBlockInteractMode();
            case ENTITY_INTERACT -> settings.getEntityInteractMode();
            case ENTITY_ATTACK -> settings.getEntityAttackMode();
        };
        if (isFakePlayer) {
            if (settings.isAllowFakePlayers()) {
                return true;
            }
            if (!settings.isAllowFakePlayersById()) {
                return false;
            }
            if (team.hasMember(actorId)) {
                return true;
            }
            return mode != AccessMode.TEAM && settings.isTrusted(actorId);
        }
        if (team.hasMember(actorId)) {
            return true;
        }
        return switch (mode) {
            case PUBLIC -> true;
            case TRUSTED -> settings.isTrusted(actorId);
            case TEAM -> false;
        };
    }

    public static boolean canPvp(ClaimManager claims, @Nullable ClaimedChunk claim, boolean attackerAdminBypass) {
        if (claim == null) {
            return true;
        }
        BondedPeaksConfig.Claim cfg = BondedPeaksConfigs.get().claim;
        if (!cfg.enableProtection) {
            return true;
        }
        if (attackerAdminBypass && cfg.allowAdminBypass) {
            return true;
        }
        return claims.getSettings(claim.teamKey()).isAllowPvp();
    }

    public static boolean canExplode(ClaimManager claims, @Nullable ClaimedChunk claim) {
        if (claim == null) {
            return true;
        }
        BondedPeaksConfig.Claim cfg = BondedPeaksConfigs.get().claim;
        if (!cfg.enableProtection || !cfg.protectExplosions) {
            return true;
        }
        return claims.getSettings(claim.teamKey()).isAllowExplosions();
    }

    public static boolean canMobGrief(ClaimManager claims, @Nullable ClaimedChunk claim) {
        if (claim == null) {
            return true;
        }
        BondedPeaksConfig.Claim cfg = BondedPeaksConfigs.get().claim;
        if (!cfg.enableProtection || !cfg.protectMobGriefing) {
            return true;
        }
        return claims.getSettings(claim.teamKey()).isAllowMobGriefing();
    }

    public static boolean canPistonMove(
        ClaimManager claims,
        ResourceKey<Level> dimension,
        ChunkPos pistonChunk,
        Collection<ChunkPos> affectedChunks
    ) {
        BondedPeaksConfig.Claim cfg = BondedPeaksConfigs.get().claim;
        if (!cfg.enableProtection || !cfg.protectBlockEdit) {
            return true;
        }
        ClaimedChunk originClaim = claims.getClaim(new ChunkDimPos(dimension, pistonChunk));
        String originTeam = originClaim == null ? null : originClaim.teamKey();
        for (ChunkPos target : affectedChunks) {
            ClaimedChunk targetClaim = claims.getClaim(new ChunkDimPos(dimension, target));
            if (targetClaim != null && !targetClaim.teamKey().equals(originTeam)) {
                return false;
            }
        }
        return true;
    }
}
