package dev.dubhe.bonded.network;

import com.mojang.logging.LogUtils;
import dev.dubhe.bonded.claim.ClaimManager;
import dev.dubhe.bonded.team.Team;
import dev.dubhe.bonded.team.TeamManager;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

final class TeamActions {
    private static final Map<ServerPlayer, Long> LAST_ACTION = new WeakHashMap<>();

    private TeamActions() {
    }

    static void execute(TeamAction action, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }
        var server = player.level().getServer();
        long tick = server.overworld().getGameTime();
        long cooldown = action.kind() == TeamAction.Kind.CLAIM_SETTING ? 2L : 5L;
        Long previous = LAST_ACTION.get(player);
        if (previous != null && tick - previous < cooldown) {
            context.reply(new TeamReply(action.requestId(), false, Component.translatable("screen.bonded_peaks.busy")));
            return;
        }
        LAST_ACTION.put(player, tick);
        if (!action.validArgument()) {
            context.reply(new TeamReply(action.requestId(), false, Component.translatable("screen.bonded_peaks.invalid_action")));
            return;
        }
        TeamManager teams = TeamManager.get(server);
        String team = teams.getTeamFor(player.getUUID()).map(Team::getName).orElse("");
        if (action.kind() == TeamAction.Kind.ACCEPT) {
            team = teams.getInvitesFor(player.getUUID(), System.currentTimeMillis()).stream()
                .filter(invite -> invite.inviterId().toString().equals(action.argument()))
                .map(invite -> invite.teamName()).findFirst().orElse("");
        }
        if (!team.equals(action.team())) {
            context.reply(new TeamReply(action.requestId(), false, Component.translatable("screen.bonded_peaks.changed")));
            TeamPackets.sendSnapshot(player, context);
            return;
        }

        if (action.kind() == TeamAction.Kind.CLAIM_SETTING) {
            executeClaimSetting(action, player, server, context);
            return;
        }
        if (action.kind() == TeamAction.Kind.UNTRUST) {
            executeUntrust(action, player, server, teams, context);
            return;
        }

        Feedback feedback = new Feedback();
        var source = player.createCommandSourceStack().withSource(feedback);
        String command = switch (action.kind()) {
            case TRUST -> "bondedpeaks claim trust " + action.argument();
            default -> {
                String base = "bondedpeaks " + action.kind().command();
                if (action.argument().isEmpty()) {
                    yield base;
                }
                String argument = switch (action.kind()) {
                    case ACCEPT, KICK, TRANSFER -> teams.resolvePlayerName(UUID.fromString(action.argument()));
                    default -> action.argument();
                };
                yield base + " " + argument;
            }
        };
        boolean success;
        try {
            success = executeCommand(server, source, command);
            if (success && action.kind() == TeamAction.Kind.DISBAND) {
                success = executeCommand(server, source, "bondedpeaks confirm");
            }
        } catch (RuntimeException exception) {
            LogUtils.getLogger().error("Team UI action {} failed for player {} in team {}", action.kind(), player.getUUID(), team, exception);
            feedback.message = Component.translatable("command.failed");
            success = false;
        }
        context.reply(new TeamReply(action.requestId(), success, feedback.message));
        TeamPackets.sendSnapshot(player, context);
    }

    private static void executeClaimSetting(
        TeamAction action,
        ServerPlayer player,
        MinecraftServer server,
        IPayloadContext context
    ) {
        int eq = action.argument().indexOf('=');
        String key = action.argument().substring(0, eq);
        String value = action.argument().substring(eq + 1);
        try {
            ClaimManager.get(server).updateSetting(player.getUUID(), key, value);
            Component keyLabel = Component.translatable("screen.bonded_peaks.perm." + key);
            Component valueLabel = formatSettingValue(value);
            context.reply(new TeamReply(
                action.requestId(),
                true,
                Component.translatable("commands.bonded_peaks.claim.setting.updated", keyLabel, valueLabel)
            ));
        } catch (TeamManager.TeamException exception) {
            context.reply(new TeamReply(action.requestId(), false, exception.toComponent()));
        } catch (RuntimeException exception) {
            LogUtils.getLogger().error("Claim setting action {} failed for player {}", action.argument(), player.getUUID(), exception);
            context.reply(new TeamReply(action.requestId(), false, Component.translatable("command.failed")));
        }
        TeamPackets.sendSnapshot(player, context);
    }

    private static void executeUntrust(
        TeamAction action,
        ServerPlayer player,
        MinecraftServer server,
        TeamManager teams,
        IPayloadContext context
    ) {
        UUID targetId = UUID.fromString(action.argument());
        try {
            Team updated = ClaimManager.get(server).untrustPlayer(player.getUUID(), targetId);
            context.reply(new TeamReply(
                action.requestId(),
                true,
                Component.translatable("commands.bonded_peaks.claim.untrust.success", teams.resolvePlayerName(targetId), updated.getName())
            ));
        } catch (TeamManager.TeamException exception) {
            context.reply(new TeamReply(action.requestId(), false, exception.toComponent()));
        } catch (RuntimeException exception) {
            LogUtils.getLogger().error("Claim untrust action {} failed for player {}", action.argument(), player.getUUID(), exception);
            context.reply(new TeamReply(action.requestId(), false, Component.translatable("command.failed")));
        }
        TeamPackets.sendSnapshot(player, context);
    }

    private static Component formatSettingValue(String value) {
        return switch (value) {
            case "team", "trusted", "public" -> Component.translatable("screen.bonded_peaks.access." + value);
            case "true" -> Component.translatable("screen.bonded_peaks.toggle.on");
            case "false" -> Component.translatable("screen.bonded_peaks.toggle.off");
            default -> Component.literal(value);
        };
    }

    private static boolean executeCommand(MinecraftServer server, CommandSourceStack source, String command) {
        boolean[] succeeded = {false};
        server.getCommands().performPrefixedCommand(
            source.withCallback((ok, result) -> succeeded[0] = ok && result > 0),
            command
        );
        return succeeded[0];
    }

    private static final class Feedback implements CommandSource {
        private Component message = Component.translatable("screen.bonded_peaks.done");

        @Override
        public void sendSystemMessage(Component message) {
            this.message = message;
        }

        @Override
        public boolean acceptsSuccess() {
            return true;
        }

        @Override
        public boolean acceptsFailure() {
            return true;
        }

        @Override
        public boolean shouldInformAdmins() {
            return false;
        }
    }
}
