package dev.dubhe.bonded.claim;

import org.jspecify.annotations.Nullable;

import java.util.List;

/** Result of a single- or multi-chunk claim or force-load operation. */
public record ClaimOperationResult(
    int affectedCount,
    int skippedCount,
    List<ClaimChange> changes,
    @Nullable String failureKey,
    Object... failureArgs
) {
    public ClaimOperationResult {
        changes = List.copyOf(changes);
        failureArgs = failureArgs == null ? new Object[0] : failureArgs.clone();
    }

    public boolean isSuccess() {
        return this.failureKey == null;
    }

    public static ClaimOperationResult failure(String failureKey, Object... failureArgs) {
        return new ClaimOperationResult(0, 0, List.of(), failureKey, failureArgs);
    }

    public static ClaimOperationResult success(int affectedCount, int skippedCount, List<ClaimChange> changes) {
        return new ClaimOperationResult(affectedCount, skippedCount, changes, null);
    }
}
