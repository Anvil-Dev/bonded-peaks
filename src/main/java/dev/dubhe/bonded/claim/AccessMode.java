package dev.dubhe.bonded.claim;

import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.Optional;

/** Access level for interactions inside a team's claimed chunks. */
public enum AccessMode {
    /** Only team members (and players with admin bypass). */
    TEAM,
    /** Team members and explicitly trusted players. */
    TRUSTED,
    /** All players. */
    PUBLIC;

    public String key() {
        return this.name().toLowerCase(Locale.ROOT);
    }

    public AccessMode next() {
        return switch (this) {
            case TEAM -> TRUSTED;
            case TRUSTED -> PUBLIC;
            case PUBLIC -> TEAM;
        };
    }

    public static Optional<AccessMode> parse(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "team" -> Optional.of(TEAM);
            case "trusted" -> Optional.of(TRUSTED);
            case "public" -> Optional.of(PUBLIC);
            default -> Optional.empty();
        };
    }
}
