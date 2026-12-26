package dev.dubhe.bonded.claim;

import java.util.Objects;

/** Delta entry emitted when a chunk claim changes; an empty {@code teamKey} means unclaimed. */
public record ClaimChange(ChunkDimPos pos, String teamKey, boolean forceLoaded) {
    public ClaimChange {
        Objects.requireNonNull(pos, "pos");
        Objects.requireNonNull(teamKey, "teamKey");
    }
}
