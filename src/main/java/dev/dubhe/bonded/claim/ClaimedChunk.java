package dev.dubhe.bonded.claim;

import java.util.Objects;
import java.util.UUID;

/** Immutable record representing a single claimed chunk and its force-load state. */
public record ClaimedChunk(
    ChunkDimPos pos,
    String teamKey,
    UUID claimedBy,
    long claimedAt,
    boolean forceLoaded,
    long forceLoadedAt
) {
    public ClaimedChunk {
        Objects.requireNonNull(pos, "pos");
        Objects.requireNonNull(teamKey, "teamKey");
        Objects.requireNonNull(claimedBy, "claimedBy");
    }

    public ClaimedChunk withForceLoaded(boolean forceLoaded, long forceLoadedAt) {
        return new ClaimedChunk(this.pos, this.teamKey, this.claimedBy, this.claimedAt, forceLoaded, forceLoadedAt);
    }
}
