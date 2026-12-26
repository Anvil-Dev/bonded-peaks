package dev.dubhe.bonded.team;

import lombok.Getter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

public class Team {
    public static final int[] DEFAULT_PALETTE = {
        0x2ECC71, // emerald
        0x3498DB, // cobalt
        0xE74C3C, // crimson
        0xF39C12, // amber
        0x9B59B6, // violet
        0x1ABC9C, // teal
        0xE67E22, // tangerine
        0x00BCD4, // cyan
        0xFF5C8A, // rose
        0x8BC34A, // lime
        0x5C6BC0, // indigo
        0xFFD54F, // gold
        0xD81B60, // magenta
        0x26A69A, // jade
        0x42A5F5, // sky
        0xFF7043  // coral
    };

    @Getter
    private final String name;
    @Getter
    private UUID owner;
    private final List<UUID> members;
    @Getter
    private final long createTime;
    @Getter
    private int color;

    public Team(String name, UUID owner, List<UUID> members, long createTime) {
        this(name, owner, members, createTime, defaultColorFor(name));
    }

    public Team(String name, UUID owner, List<UUID> members, long createTime, int color) {
        this.name = Objects.requireNonNull(name, "name");
        this.owner = Objects.requireNonNull(owner, "owner");
        this.members = new ArrayList<>(Objects.requireNonNull(members, "members"));
        if (!this.members.contains(owner)) {
            this.members.addFirst(owner);
        }
        this.createTime = createTime;
        this.color = color & 0xFFFFFF;
    }

    public static int defaultColorFor(String name) {
        Objects.requireNonNull(name, "name");
        int index = Math.floorMod(name.toLowerCase(Locale.ROOT).hashCode(), DEFAULT_PALETTE.length);
        return DEFAULT_PALETTE[index];
    }

    public static Team create(String name, UUID owner, long createTime) {
        return new Team(name, owner, List.of(owner), createTime);
    }

    public void setColor(int color) {
        this.color = color & 0xFFFFFF;
    }

    public List<UUID> getMembers() {
        return Collections.unmodifiableList(this.members);
    }

    public boolean isOwner(UUID playerId) {
        return this.owner.equals(playerId);
    }

    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    public boolean hasMember(UUID playerId) {
        return this.members.contains(playerId);
    }

    public int getMemberCount() {
        return this.members.size();
    }

    public void addMember(UUID playerId) {
        if (!this.members.contains(playerId)) {
            this.members.add(playerId);
        }
    }

    public void removeMember(UUID playerId) {
        this.members.remove(playerId);
    }

    public void transferOwnership(UUID newOwner) {
        if (!this.members.contains(newOwner)) {
            throw new IllegalArgumentException("New owner must be a member of the team.");
        }
        this.owner = newOwner;
        this.members.remove(newOwner);
        this.members.addFirst(newOwner);
    }
}
