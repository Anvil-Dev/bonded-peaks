package dev.dubhe.bonded.network;

import dev.dubhe.bonded.BondedPeaks;
import dev.dubhe.bonded.claim.AccessMode;
import dev.dubhe.bonded.claim.TeamClaimSettings;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** 当前玩家的队伍、邀请与领地权限快照，在线状态由服务端提供。 */
public record TeamSnapshot(
    String name,
    List<Member> members,
    List<Invite> invites,
    ClaimSettings claimSettings,
    List<TrustedPlayer> trustedPlayers
) implements CustomPacketPayload {
    public static final Type<TeamSnapshot> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BondedPeaks.MOD_ID, "team_snapshot"));
    private static final StreamCodec<FriendlyByteBuf, Member> MEMBER_CODEC = StreamCodec.of((buffer, member) -> {
        buffer.writeUUID(member.id);
        buffer.writeUtf(member.name);
        buffer.writeBoolean(member.owner);
        buffer.writeBoolean(member.online);
    }, buffer -> new Member(buffer.readUUID(), buffer.readUtf(), buffer.readBoolean(), buffer.readBoolean()));
    private static final StreamCodec<FriendlyByteBuf, Invite> INVITE_CODEC = StreamCodec.of((buffer, invite) -> {
        buffer.writeUtf(invite.team);
        buffer.writeUUID(invite.inviterId);
        buffer.writeUtf(invite.inviter);
        buffer.writeVarInt(invite.remainingSeconds);
    }, buffer -> new Invite(buffer.readUtf(), buffer.readUUID(), buffer.readUtf(), buffer.readVarInt()));
    private static final StreamCodec<FriendlyByteBuf, ClaimSettings> CLAIM_SETTINGS_CODEC = StreamCodec.of((buffer, settings) -> {
        buffer.writeEnum(settings.blockEdit);
        buffer.writeEnum(settings.blockInteract);
        buffer.writeEnum(settings.entityInteract);
        buffer.writeEnum(settings.entityAttack);
        buffer.writeBoolean(settings.allowExplosions);
        buffer.writeBoolean(settings.allowMobGriefing);
        buffer.writeBoolean(settings.allowFakePlayers);
        buffer.writeBoolean(settings.allowFakePlayersById);
        buffer.writeBoolean(settings.allowPvp);
    }, buffer -> new ClaimSettings(
        buffer.readEnum(AccessMode.class),
        buffer.readEnum(AccessMode.class),
        buffer.readEnum(AccessMode.class),
        buffer.readEnum(AccessMode.class),
        buffer.readBoolean(),
        buffer.readBoolean(),
        buffer.readBoolean(),
        buffer.readBoolean(),
        buffer.readBoolean()
    ));
    private static final StreamCodec<FriendlyByteBuf, TrustedPlayer> TRUSTED_CODEC = StreamCodec.of((buffer, trusted) -> {
        buffer.writeUUID(trusted.id);
        buffer.writeUtf(trusted.name);
        buffer.writeBoolean(trusted.online);
    }, buffer -> new TrustedPlayer(buffer.readUUID(), buffer.readUtf(), buffer.readBoolean()));
    public static final StreamCodec<FriendlyByteBuf, TeamSnapshot> CODEC = StreamCodec.composite(
        ByteBufCodecs.STRING_UTF8, TeamSnapshot::name,
        MEMBER_CODEC.apply(ByteBufCodecs.list()), TeamSnapshot::members,
        INVITE_CODEC.apply(ByteBufCodecs.list()), TeamSnapshot::invites,
        CLAIM_SETTINGS_CODEC, TeamSnapshot::claimSettings,
        TRUSTED_CODEC.apply(ByteBufCodecs.list()), TeamSnapshot::trustedPlayers,
        TeamSnapshot::new
    );

    public TeamSnapshot(String name, List<Member> members, List<Invite> invites) {
        this(name, members, invites, ClaimSettings.DEFAULT, List.of());
    }

    public TeamSnapshot {
        members = List.copyOf(members);
        invites = List.copyOf(invites);
        claimSettings = Objects.requireNonNull(claimSettings, "claimSettings");
        trustedPlayers = List.copyOf(trustedPlayers);
    }

    @Override
    public Type<TeamSnapshot> type() {
        return TYPE;
    }

    /** 成员身份用于操作目标校验，名称仅用于显示。 */
    public record Member(UUID id, String name, boolean owner, boolean online) {
    }

    /** 剩余秒数由服务端计算，避免客户端时钟偏移。 */
    public record Invite(String team, UUID inviterId, String inviter, int remainingSeconds) {
    }

    /** 领地权限快照，与服务端 {@link TeamClaimSettings} 字段对应。 */
    public record ClaimSettings(
        AccessMode blockEdit,
        AccessMode blockInteract,
        AccessMode entityInteract,
        AccessMode entityAttack,
        boolean allowExplosions,
        boolean allowMobGriefing,
        boolean allowFakePlayers,
        boolean allowFakePlayersById,
        boolean allowPvp
    ) {
        public static final ClaimSettings DEFAULT = from(new TeamClaimSettings());

        public ClaimSettings {
            Objects.requireNonNull(blockEdit, "blockEdit");
            Objects.requireNonNull(blockInteract, "blockInteract");
            Objects.requireNonNull(entityInteract, "entityInteract");
            Objects.requireNonNull(entityAttack, "entityAttack");
        }

        public static ClaimSettings from(TeamClaimSettings settings) {
            return new ClaimSettings(
                settings.getBlockEditMode(),
                settings.getBlockInteractMode(),
                settings.getEntityInteractMode(),
                settings.getEntityAttackMode(),
                settings.isAllowExplosions(),
                settings.isAllowMobGriefing(),
                settings.isAllowFakePlayers(),
                settings.isAllowFakePlayersById(),
                settings.isAllowPvp()
            );
        }
    }

    /** 领地信任玩家条目，在线状态由服务端提供。 */
    public record TrustedPlayer(UUID id, String name, boolean online) {
    }
}
