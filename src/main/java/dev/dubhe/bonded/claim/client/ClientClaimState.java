package dev.dubhe.bonded.claim.client;

import dev.dubhe.bonded.claim.ChunkDimPos;
import dev.dubhe.bonded.claim.network.ClaimActionPayload;
import dev.dubhe.bonded.claim.network.ClaimActionReplyPayload;
import dev.dubhe.bonded.claim.network.ClaimDeltaPayload;
import dev.dubhe.bonded.claim.network.ClaimQuotaPayload;
import dev.dubhe.bonded.team.TeamManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Thread-safe client cache of synced chunk claims, team metadata, quota, and action feedback. */
public final class ClientClaimState {
    private static final long FEEDBACK_DURATION_MILLIS = 4_000L;
    private static final Object LOCK = new Object();

    private static final Map<ChunkDimPos, ClientClaimEntry> CLAIMS = new HashMap<>();
    private static final Map<String, ClaimDeltaPayload.TeamMeta> TEAMS = new HashMap<>();

    private static volatile Map<ChunkDimPos, ClientClaimEntry> claimsSnapshot = Map.of();
    private static volatile Map<String, ClaimDeltaPayload.TeamMeta> teamsSnapshot = Map.of();
    private static volatile ClaimQuotaPayload quota = ClaimQuotaPayload.EMPTY;
    private static volatile @Nullable Component lastFeedback;
    private static volatile long feedbackExpiresAtMillis;

    private ClientClaimState() {
    }

    public static boolean supported() {
        var connection = Minecraft.getInstance().getConnection();
        return connection != null && connection.hasChannel(ClaimActionPayload.TYPE);
    }

    public static void applyDelta(ClaimDeltaPayload payload) {
        Objects.requireNonNull(payload, "payload");
        boolean changed;
        synchronized (LOCK) {
            Map<ChunkDimPos, ClientClaimEntry> beforeClaims = payload.fullReset() ? claimsSnapshot : null;
            Map<String, ClaimDeltaPayload.TeamMeta> beforeTeams = payload.fullReset() ? teamsSnapshot : null;
            changed = false;

            if (payload.fullReset()) {
                CLAIMS.clear();
                TEAMS.clear();
            }

            for (ClaimDeltaPayload.TeamMeta team : payload.teams()) {
                String key = TeamManager.normalizeKey(team.teamKey());
                ClaimDeltaPayload.TeamMeta previous = TEAMS.put(key, team);
                if (!Objects.equals(previous, team)) {
                    changed = true;
                }
            }

            for (ClaimDeltaPayload.ChunkEntry entry : payload.chunks()) {
                ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, entry.dimensionId());
                ChunkDimPos dimPos = ChunkDimPos.of(dimension, entry.chunkX(), entry.chunkZ());
                if (entry.teamKey().isEmpty()) {
                    if (CLAIMS.remove(dimPos) != null) {
                        changed = true;
                    }
                } else {
                    String teamKey = TeamManager.normalizeKey(entry.teamKey());
                    ClientClaimEntry value = new ClientClaimEntry(teamKey, entry.forceLoaded());
                    ClientClaimEntry previous = CLAIMS.put(dimPos, value);
                    if (!Objects.equals(previous, value)) {
                        changed = true;
                    }
                }
            }

            if (payload.fullReset()) {
                changed = !CLAIMS.equals(beforeClaims) || !TEAMS.equals(beforeTeams);
            }

            if (changed) {
                claimsSnapshot = Map.copyOf(CLAIMS);
                teamsSnapshot = Map.copyOf(TEAMS);
            }
        }
        if (changed) {
            NeoForge.EVENT_BUS.post(new Changed());
        }
    }

    public static void applyQuota(ClaimQuotaPayload payload) {
        quota = Objects.requireNonNull(payload, "payload");
    }

    public static void applyReply(ClaimActionReplyPayload payload) {
        Objects.requireNonNull(payload, "payload");
        lastFeedback = payload.message();
        feedbackExpiresAtMillis = System.currentTimeMillis() + FEEDBACK_DURATION_MILLIS;
    }

    public static void clear() {
        boolean hadData;
        synchronized (LOCK) {
            hadData = !CLAIMS.isEmpty() || !TEAMS.isEmpty();
            CLAIMS.clear();
            TEAMS.clear();
            claimsSnapshot = Map.of();
            teamsSnapshot = Map.of();
            quota = ClaimQuotaPayload.EMPTY;
            lastFeedback = null;
            feedbackExpiresAtMillis = 0L;
        }
        if (hadData) {
            NeoForge.EVENT_BUS.post(new Changed());
        }
    }

    public static void sendAction(
        ClaimActionPayload.Action action,
        ResourceKey<Level> dimension,
        Collection<ChunkPos> chunks
    ) {
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(dimension, "dimension");
        Objects.requireNonNull(chunks, "chunks");
        if (!supported()) {
            return;
        }

        if (action == ClaimActionPayload.Action.UNCLAIM_ALL || action == ClaimActionPayload.Action.UNFORCE_LOAD_ALL) {
            ClientPacketDistributor.sendToServer(new ClaimActionPayload(UUID.randomUUID(), action, dimension, List.of()));
            return;
        }

        Set<ChunkPos> unique = new LinkedHashSet<>(chunks);
        if (unique.isEmpty()) {
            return;
        }
        List<ChunkPos> ordered = new ArrayList<>(unique);
        for (int offset = 0; offset < ordered.size(); offset += ClaimActionPayload.MAX_CHUNKS) {
            int end = Math.min(ordered.size(), offset + ClaimActionPayload.MAX_CHUNKS);
            ClientPacketDistributor.sendToServer(new ClaimActionPayload(
                UUID.randomUUID(),
                action,
                dimension,
                ordered.subList(offset, end)
            ));
        }
    }

    public static Map<ChunkDimPos, ClientClaimEntry> allClaims() {
        return claimsSnapshot;
    }

    public static @Nullable ClientClaimEntry claimAt(ResourceKey<Level> dimension, ChunkPos chunk) {
        return claimsSnapshot.get(new ChunkDimPos(dimension, chunk));
    }

    public static ClaimDeltaPayload.@Nullable TeamMeta teamMeta(String teamKey) {
        if (teamKey == null || teamKey.isEmpty()) {
            return null;
        }
        return teamsSnapshot.get(TeamManager.normalizeKey(teamKey));
    }

    public static ClaimQuotaPayload quota() {
        return quota;
    }

    public static @Nullable Component lastFeedback() {
        Component feedback = lastFeedback;
        if (feedback == null) {
            return null;
        }
        if (System.currentTimeMillis() > feedbackExpiresAtMillis) {
            lastFeedback = null;
            return null;
        }
        return feedback;
    }

    /** Cached claim ownership and force-load flag for one chunk. */
    public record ClientClaimEntry(String teamKey, boolean forceLoaded) {
        public ClientClaimEntry {
            Objects.requireNonNull(teamKey, "teamKey");
        }
    }

    /** Posted on {@link NeoForge#EVENT_BUS} whenever cached claims or team metadata change. */
    public static final class Changed extends Event {
        public Changed() {
        }
    }
}
