package dev.dubhe.bonded.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.dubhe.bonded.claim.ChunkDimPos;
import dev.dubhe.bonded.claim.ClaimManager;
import dev.dubhe.bonded.claim.ClaimOperationResult;
import dev.dubhe.bonded.claim.ClaimedChunk;
import dev.dubhe.bonded.claim.TeamClaimSettings;
import dev.dubhe.bonded.claim.network.ClaimActionHandler;
import dev.dubhe.bonded.claim.network.ClaimActionPayload;
import dev.dubhe.bonded.claim.network.ClaimSyncService;
import dev.dubhe.bonded.team.Team;
import dev.dubhe.bonded.team.TeamManager;
import dev.dubhe.bonded.team.TeamManager.TeamException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import com.mojang.authlib.GameProfile;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** Registers standalone claiming, force-loading, protection, admin, and team color commands. */
@SuppressWarnings("resource")
final class ClaimCommands {
    private static final int MAX_RADIUS = 8;
    private static final int MAX_LIST_ENTRIES = 20;

    private ClaimCommands() {
    }

    static void register(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(buildClaimNode());
        root.then(buildUnclaimNode());
        root.then(buildForceLoadNode());
        root.then(buildUnforceLoadNode());
        root.then(buildColorNode());
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildClaimNode() {
        return Commands.literal("claim")
            .executes(ctx -> runAreaAction(ctx, ClaimActionPayload.Action.CLAIM, 0))
            .then(Commands.argument("radius", IntegerArgumentType.integer(0, MAX_RADIUS))
                .executes(ctx -> runAreaAction(ctx, ClaimActionPayload.Action.CLAIM, IntegerArgumentType.getInteger(ctx, "radius"))))
            .then(Commands.literal("at")
                .then(Commands.argument("chunkX", IntegerArgumentType.integer())
                    .then(Commands.argument("chunkZ", IntegerArgumentType.integer())
                        .executes(ctx -> runAtAction(
                            ctx,
                            ClaimActionPayload.Action.CLAIM,
                            IntegerArgumentType.getInteger(ctx, "chunkX"),
                            IntegerArgumentType.getInteger(ctx, "chunkZ")
                        )))))
            .then(Commands.literal("info").executes(ClaimCommands::showChunkInfo))
            .then(Commands.literal("list").executes(ClaimCommands::listTeamClaims))
            .then(Commands.literal("map").executes(ClaimCommands::showClaimMap))
            .then(Commands.literal("trust")
                .then(Commands.argument("player", GameProfileArgument.gameProfile())
                    .executes(ClaimCommands::trustPlayer)))
            .then(Commands.literal("untrust")
                .then(Commands.argument("player", GameProfileArgument.gameProfile())
                    .executes(ClaimCommands::untrustPlayer)))
            .then(Commands.literal("trusted").executes(ClaimCommands::listTrusted))
            .then(buildSettingNode())
            .then(buildAdminNode());
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildSettingNode() {
        LiteralArgumentBuilder<CommandSourceStack> node = Commands.literal("setting")
            .executes(ClaimCommands::showSettings);

        for (String key : List.of("block_edit", "block_interact", "entity_interact", "entity_attack")) {
            LiteralArgumentBuilder<CommandSourceStack> keyNode = Commands.literal(key);
            for (String value : List.of("team", "trusted", "public")) {
                keyNode.then(Commands.literal(value)
                    .executes(ctx -> updateSetting(ctx, key, value)));
            }
            node.then(keyNode);
        }

        for (String key : List.of("explosions", "mob_griefing", "fake_players", "fake_players_by_id", "pvp")) {
            LiteralArgumentBuilder<CommandSourceStack> keyNode = Commands.literal(key);
            for (String value : List.of("true", "false")) {
                keyNode.then(Commands.literal(value)
                    .executes(ctx -> updateSetting(ctx, key, value)));
            }
            node.then(keyNode);
        }

        return node;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildAdminNode() {
        return Commands.literal("admin")
            .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
            .then(Commands.literal("bypass").executes(ClaimCommands::adminBypass))
            .then(Commands.literal("unclaim")
                .executes(ctx -> adminUnclaimArea(ctx, 0))
                .then(Commands.argument("radius", IntegerArgumentType.integer(0, MAX_RADIUS))
                    .executes(ctx -> adminUnclaimArea(ctx, IntegerArgumentType.getInteger(ctx, "radius")))))
            .then(Commands.literal("unclaim_team")
                .then(Commands.argument("teamName", StringArgumentType.greedyString())
                    .executes(ClaimCommands::adminUnclaimTeam)))
            .then(Commands.literal("extra_claims")
                .then(Commands.argument("teamName", StringArgumentType.string())
                    .then(Commands.argument("amount", IntegerArgumentType.integer(0, 10_000))
                        .executes(ClaimCommands::adminExtraClaims))))
            .then(Commands.literal("extra_forceloads")
                .then(Commands.argument("teamName", StringArgumentType.string())
                    .then(Commands.argument("amount", IntegerArgumentType.integer(0, 10_000))
                        .executes(ClaimCommands::adminExtraForceLoads))))
            .then(Commands.literal("info").executes(ClaimCommands::adminInfo));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildUnclaimNode() {
        return Commands.literal("unclaim")
            .executes(ctx -> runAreaAction(ctx, ClaimActionPayload.Action.UNCLAIM, 0))
            .then(Commands.argument("radius", IntegerArgumentType.integer(0, MAX_RADIUS))
                .executes(ctx -> runAreaAction(ctx, ClaimActionPayload.Action.UNCLAIM, IntegerArgumentType.getInteger(ctx, "radius"))))
            .then(Commands.literal("at")
                .then(Commands.argument("chunkX", IntegerArgumentType.integer())
                    .then(Commands.argument("chunkZ", IntegerArgumentType.integer())
                        .executes(ctx -> runAtAction(
                            ctx,
                            ClaimActionPayload.Action.UNCLAIM,
                            IntegerArgumentType.getInteger(ctx, "chunkX"),
                            IntegerArgumentType.getInteger(ctx, "chunkZ")
                        )))))
            .then(Commands.literal("all").executes(ClaimCommands::unclaimCurrentDimension))
            .then(Commands.literal("all_dimensions").executes(ClaimCommands::unclaimAllDimensions));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildForceLoadNode() {
        return Commands.literal("forceload")
            .executes(ctx -> runAreaAction(ctx, ClaimActionPayload.Action.FORCE_LOAD, 0))
            .then(Commands.argument("radius", IntegerArgumentType.integer(0, MAX_RADIUS))
                .executes(ctx -> runAreaAction(ctx, ClaimActionPayload.Action.FORCE_LOAD, IntegerArgumentType.getInteger(ctx, "radius"))))
            .then(Commands.literal("at")
                .then(Commands.argument("chunkX", IntegerArgumentType.integer())
                    .then(Commands.argument("chunkZ", IntegerArgumentType.integer())
                        .executes(ctx -> runAtAction(
                            ctx,
                            ClaimActionPayload.Action.FORCE_LOAD,
                            IntegerArgumentType.getInteger(ctx, "chunkX"),
                            IntegerArgumentType.getInteger(ctx, "chunkZ")
                        )))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildUnforceLoadNode() {
        return Commands.literal("unforceload")
            .executes(ctx -> runAreaAction(ctx, ClaimActionPayload.Action.UNFORCE_LOAD, 0))
            .then(Commands.argument("radius", IntegerArgumentType.integer(0, MAX_RADIUS))
                .executes(ctx -> runAreaAction(ctx, ClaimActionPayload.Action.UNFORCE_LOAD, IntegerArgumentType.getInteger(ctx, "radius"))))
            .then(Commands.literal("at")
                .then(Commands.argument("chunkX", IntegerArgumentType.integer())
                    .then(Commands.argument("chunkZ", IntegerArgumentType.integer())
                        .executes(ctx -> runAtAction(
                            ctx,
                            ClaimActionPayload.Action.UNFORCE_LOAD,
                            IntegerArgumentType.getInteger(ctx, "chunkX"),
                            IntegerArgumentType.getInteger(ctx, "chunkZ")
                        )))))
            .then(Commands.literal("all").executes(ClaimCommands::unforceLoadAll));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildColorNode() {
        return Commands.literal("color")
            .then(Commands.argument("hex", StringArgumentType.greedyString())
                .executes(ClaimCommands::setTeamColor));
    }

    private static int runAreaAction(
        CommandContext<CommandSourceStack> context,
        ClaimActionPayload.Action action,
        int radius
    ) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        List<ChunkPos> chunks = collectSquare(player.chunkPosition(), radius);
        return executeClaimAction(context.getSource(), player, action, player.level().dimension(), chunks);
    }

    private static int runAtAction(
        CommandContext<CommandSourceStack> context,
        ClaimActionPayload.Action action,
        int chunkX,
        int chunkZ
    ) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        return executeClaimAction(context.getSource(), player, action, player.level().dimension(), List.of(new ChunkPos(chunkX, chunkZ)));
    }

    private static int unclaimCurrentDimension(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        MinecraftServer server = context.getSource().getServer();
        TeamManager teams = TeamManager.get(server);
        ClaimManager claims = ClaimManager.get(server);
        Team team = teams.getTeamFor(player.getUUID()).orElse(null);
        if (team == null) {
            context.getSource().sendFailure(Component.translatable("commands.bonded_peaks.claim.no_team"));
            return 0;
        }
        ResourceKey<Level> dimension = player.level().dimension();
        String teamKey = TeamManager.normalizeKey(team.getName());
        List<ChunkPos> dimChunks = new ArrayList<>();
        for (ClaimedChunk claim : claims.getClaimsForTeam(teamKey)) {
            if (claim.pos().dimension().equals(dimension)) {
                dimChunks.add(claim.pos().pos());
            }
        }
        if (dimChunks.isEmpty()) {
            context.getSource().sendFailure(Component.translatable("commands.bonded_peaks.claim.not_claimed"));
            return 0;
        }
        return executeClaimAction(context.getSource(), player, ClaimActionPayload.Action.UNCLAIM, dimension, dimChunks);
    }

    private static int unclaimAllDimensions(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        ClaimManager claims = ClaimManager.get(context.getSource().getServer());
        ClaimOperationResult result = claims.unclaimAll(player.getUUID());
        return replyResult(context.getSource(), ClaimActionPayload.Action.UNCLAIM_ALL, result);
    }

    private static int unforceLoadAll(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        ClaimManager claims = ClaimManager.get(context.getSource().getServer());
        ClaimOperationResult result = claims.unforceLoadAll(player.getUUID());
        return replyResult(context.getSource(), ClaimActionPayload.Action.UNFORCE_LOAD_ALL, result);
    }

    private static int executeClaimAction(
        CommandSourceStack source,
        ServerPlayer player,
        ClaimActionPayload.Action action,
        ResourceKey<Level> dimension,
        Collection<ChunkPos> chunks
    ) {
        ClaimManager claims = ClaimManager.get(source.getServer());
        long now = System.currentTimeMillis();
        ClaimOperationResult result = switch (action) {
            case CLAIM -> claims.claimChunks(player.getUUID(), dimension, chunks, player.chunkPosition(), player.level().dimension(), now);
            case UNCLAIM -> claims.unclaimChunks(player.getUUID(), dimension, chunks);
            case FORCE_LOAD -> claims.forceLoadChunks(player.getUUID(), dimension, chunks, now);
            case UNFORCE_LOAD -> claims.unforceLoadChunks(player.getUUID(), dimension, chunks);
            case UNCLAIM_ALL -> claims.unclaimAll(player.getUUID());
            case UNFORCE_LOAD_ALL -> claims.unforceLoadAll(player.getUUID());
        };
        return replyResult(source, action, result);
    }

    private static int replyResult(CommandSourceStack source, ClaimActionPayload.Action action, ClaimOperationResult result) {
        Component message = ClaimActionHandler.formatResultMessage(action, result);
        if (result.isSuccess()) {
            source.sendSuccess(() -> message, false);
            return result.affectedCount();
        }
        source.sendFailure(message);
        return 0;
    }

    private static int showChunkInfo(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        MinecraftServer server = context.getSource().getServer();
        TeamManager teams = TeamManager.get(server);
        ClaimManager claims = ClaimManager.get(server);
        ChunkDimPos dimPos = new ChunkDimPos(player.level().dimension(), player.chunkPosition());
        ClaimedChunk claim = claims.getClaim(dimPos);
        if (claim == null) {
            sendSuccess(context.getSource(), Component.translatable(
                "commands.bonded_peaks.claim.info.unclaimed",
                dimPos.dimensionId(),
                dimPos.x(),
                dimPos.z()
            ));
            return 1;
        }
        Team ownerTeam = teams.getTeamByKey(claim.teamKey()).orElse(null);
        String teamName = ownerTeam != null ? ownerTeam.getName() : claims.resolveTeamDisplayName(claim.teamKey());
        int color = ownerTeam != null ? ownerTeam.getColor() : Team.defaultColorFor(teamName);
        Component teamComponent = Component.literal(teamName).withColor(color);
        Component forceLoadState = Component.translatable(
            claim.forceLoaded() ? "commands.bonded_peaks.claim.value.yes" : "commands.bonded_peaks.claim.value.no"
        );
        sendSuccess(context.getSource(), Component.translatable(
            "commands.bonded_peaks.claim.info.header",
            dimPos.dimensionId(),
            dimPos.x(),
            dimPos.z()
        ));
        sendSuccess(context.getSource(), Component.translatable("commands.bonded_peaks.claim.info.owner", teamComponent));
        sendSuccess(context.getSource(), Component.translatable("commands.bonded_peaks.claim.info.forceloaded", forceLoadState));
        return 1;
    }

    private static int listTeamClaims(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        MinecraftServer server = context.getSource().getServer();
        TeamManager teams = TeamManager.get(server);
        ClaimManager claims = ClaimManager.get(server);
        Team team = teams.getTeamFor(player.getUUID()).orElse(null);
        if (team == null) {
            context.getSource().sendFailure(Component.translatable("commands.bonded_peaks.claim.no_team"));
            return 0;
        }
        String teamKey = TeamManager.normalizeKey(team.getName());
        List<ClaimedChunk> list = claims.getClaimsForTeam(teamKey);
        int maxClaims = claims.getMaxClaims(team);
        int forceLoaded = claims.getForceLoadedCount(teamKey);
        int maxForceLoads = claims.getMaxForceLoads(team);
        sendSuccess(context.getSource(), Component.translatable(
            "commands.bonded_peaks.claim.list.header",
            team.getName(),
            list.size(),
            maxClaims,
            forceLoaded,
            maxForceLoads
        ));
        if (list.isEmpty()) {
            sendSuccess(context.getSource(), Component.translatable("commands.bonded_peaks.claim.list.empty"));
            return 1;
        }
        int shown = Math.min(MAX_LIST_ENTRIES, list.size());
        for (int i = 0; i < shown; i++) {
            ClaimedChunk claim = list.get(i);
            String key = claim.forceLoaded()
                ? "commands.bonded_peaks.claim.list.entry_forceloaded"
                : "commands.bonded_peaks.claim.list.entry";
            sendSuccess(context.getSource(), Component.translatable(
                key,
                claim.pos().dimensionId(),
                claim.pos().x(),
                claim.pos().z()
            ));
        }
        if (list.size() > shown) {
            sendSuccess(context.getSource(), Component.translatable(
                "commands.bonded_peaks.claim.list.truncated",
                list.size() - shown
            ));
        }
        return list.size();
    }

    private static int showClaimMap(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        MinecraftServer server = context.getSource().getServer();
        TeamManager teams = TeamManager.get(server);
        ClaimManager claims = ClaimManager.get(server);
        ResourceKey<Level> dimension = player.level().dimension();
        List<Component> lines = ClaimAsciiMap.render(player.chunkPosition(), ClaimAsciiMap.DEFAULT_RADIUS, pos -> {
            ClaimedChunk claim = claims.getClaim(new ChunkDimPos(dimension, pos));
            if (claim == null) {
                return null;
            }
            Team team = teams.getTeamByKey(claim.teamKey()).orElse(null);
            String name = team != null ? team.getName() : claims.resolveTeamDisplayName(claim.teamKey());
            int color = team != null ? team.getColor() : Team.defaultColorFor(name);
            return new ClaimAsciiMap.CellInfo(name, color, claim.forceLoaded());
        });
        for (Component line : lines) {
            player.sendSystemMessage(line);
        }
        return 1;
    }

    private static int trustPlayer(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        ClaimManager claims = ClaimManager.get(context.getSource().getServer());
        try {
            GameProfile target = resolveSingleProfile(context, "player");
            Team team = claims.trustPlayer(player.getUUID(), target.getId());
            sendSuccess(context.getSource(), Component.translatable(
                "commands.bonded_peaks.claim.trust.success",
                target.getName(),
                team.getName()
            ));
            return 1;
        } catch (TeamException exception) {
            context.getSource().sendFailure(exception.toComponent());
            return 0;
        }
    }

    private static int untrustPlayer(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        ClaimManager claims = ClaimManager.get(context.getSource().getServer());
        try {
            GameProfile target = resolveSingleProfile(context, "player");
            Team team = claims.untrustPlayer(player.getUUID(), target.getId());
            sendSuccess(context.getSource(), Component.translatable(
                "commands.bonded_peaks.claim.untrust.success",
                target.getName(),
                team.getName()
            ));
            return 1;
        } catch (TeamException exception) {
            context.getSource().sendFailure(exception.toComponent());
            return 0;
        }
    }

    private static int listTrusted(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        MinecraftServer server = context.getSource().getServer();
        TeamManager teams = TeamManager.get(server);
        ClaimManager claims = ClaimManager.get(server);
        Team team = teams.getTeamFor(player.getUUID()).orElse(null);
        if (team == null) {
            context.getSource().sendFailure(Component.translatable("commands.bonded_peaks.claim.no_team"));
            return 0;
        }
        Set<UUID> trusted = claims.getSettings(TeamManager.normalizeKey(team.getName())).getTrustedPlayers();
        if (trusted.isEmpty()) {
            sendSuccess(context.getSource(), Component.translatable("commands.bonded_peaks.claim.trusted.empty"));
            return 1;
        }
        List<String> names = trusted.stream().map(teams::resolvePlayerName).toList();
        sendSuccess(context.getSource(), Component.translatable(
            "commands.bonded_peaks.claim.trusted.list",
            String.join(", ", names)
        ));
        return names.size();
    }

    private static int showSettings(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        MinecraftServer server = context.getSource().getServer();
        Team team = TeamManager.get(server).getTeamFor(player.getUUID()).orElse(null);
        if (team == null) {
            context.getSource().sendFailure(Component.translatable("commands.bonded_peaks.claim.no_team"));
            return 0;
        }
        TeamClaimSettings settings = ClaimManager.get(server).getSettings(TeamManager.normalizeKey(team.getName()));
        sendSuccess(context.getSource(), Component.translatable("commands.bonded_peaks.claim.setting.header", team.getName()));
        sendSettingLine(context.getSource(), "block_edit", settings.getBlockEditMode().key());
        sendSettingLine(context.getSource(), "block_interact", settings.getBlockInteractMode().key());
        sendSettingLine(context.getSource(), "entity_interact", settings.getEntityInteractMode().key());
        sendSettingLine(context.getSource(), "entity_attack", settings.getEntityAttackMode().key());
        sendSettingLine(context.getSource(), "explosions", Boolean.toString(settings.isAllowExplosions()));
        sendSettingLine(context.getSource(), "mob_griefing", Boolean.toString(settings.isAllowMobGriefing()));
        sendSettingLine(context.getSource(), "fake_players", Boolean.toString(settings.isAllowFakePlayers()));
        sendSettingLine(context.getSource(), "fake_players_by_id", Boolean.toString(settings.isAllowFakePlayersById()));
        sendSettingLine(context.getSource(), "pvp", Boolean.toString(settings.isAllowPvp()));
        return 1;
    }

    private static void sendSettingLine(CommandSourceStack source, String key, String value) {
        sendSuccess(source, Component.translatable("commands.bonded_peaks.claim.setting.entry", key, value));
    }

    private static int updateSetting(CommandContext<CommandSourceStack> context, String key, String value)
        throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        ClaimManager claims = ClaimManager.get(context.getSource().getServer());
        try {
            claims.updateSetting(player.getUUID(), key, value);
            sendSuccess(context.getSource(), Component.translatable("commands.bonded_peaks.claim.setting.updated", key, value));
            return 1;
        } catch (TeamException exception) {
            context.getSource().sendFailure(exception.toComponent());
            return 0;
        }
    }

    private static int adminBypass(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        ClaimManager claims = ClaimManager.get(context.getSource().getServer());
        boolean enabled = claims.toggleAdminBypass(player.getUUID());
        ClaimSyncService.sendQuotaTo(player);
        sendSuccess(context.getSource(), Component.translatable(
            enabled ? "commands.bonded_peaks.claim.admin.bypass.on" : "commands.bonded_peaks.claim.admin.bypass.off"
        ));
        return 1;
    }

    private static int adminUnclaimArea(CommandContext<CommandSourceStack> context, int radius) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        ClaimManager claims = ClaimManager.get(context.getSource().getServer());
        ClaimOperationResult result = claims.adminUnclaimChunks(
            player.level().dimension(),
            collectSquare(player.chunkPosition(), radius)
        );
        return replyResult(context.getSource(), ClaimActionPayload.Action.UNCLAIM, result);
    }

    private static int adminUnclaimTeam(CommandContext<CommandSourceStack> context) {
        String teamName = StringArgumentType.getString(context, "teamName");
        ClaimManager claims = ClaimManager.get(context.getSource().getServer());
        ClaimOperationResult result = claims.adminUnclaimTeam(teamName);
        if (result.isSuccess()) {
            sendSuccess(context.getSource(), Component.translatable(
                "commands.bonded_peaks.claim.admin.unclaim_team.success",
                teamName,
                result.affectedCount()
            ));
            return result.affectedCount();
        }
        context.getSource().sendFailure(Component.translatable(result.failureKey(), result.failureArgs()));
        return 0;
    }

    private static int adminExtraClaims(CommandContext<CommandSourceStack> context) {
        MinecraftServer server = context.getSource().getServer();
        String teamName = StringArgumentType.getString(context, "teamName");
        int amount = IntegerArgumentType.getInteger(context, "amount");
        Team team = TeamManager.get(server).getTeamByKey(teamName).orElse(null);
        if (team == null) {
            context.getSource().sendFailure(Component.translatable("commands.bonded_peaks.info.not_found", teamName));
            return 0;
        }
        ClaimManager.get(server).setExtraClaims(team.getName(), amount);
        ClaimSyncService.sendQuotaToTeam(server, TeamManager.normalizeKey(team.getName()));
        sendSuccess(context.getSource(), Component.translatable(
            "commands.bonded_peaks.claim.admin.extra_claims.success",
            team.getName(),
            amount
        ));
        return 1;
    }

    private static int adminExtraForceLoads(CommandContext<CommandSourceStack> context) {
        MinecraftServer server = context.getSource().getServer();
        String teamName = StringArgumentType.getString(context, "teamName");
        int amount = IntegerArgumentType.getInteger(context, "amount");
        Team team = TeamManager.get(server).getTeamByKey(teamName).orElse(null);
        if (team == null) {
            context.getSource().sendFailure(Component.translatable("commands.bonded_peaks.info.not_found", teamName));
            return 0;
        }
        ClaimManager.get(server).setExtraForceLoads(team.getName(), amount);
        ClaimSyncService.sendQuotaToTeam(server, TeamManager.normalizeKey(team.getName()));
        sendSuccess(context.getSource(), Component.translatable(
            "commands.bonded_peaks.claim.admin.extra_forceloads.success",
            team.getName(),
            amount
        ));
        return 1;
    }

    private static int adminInfo(CommandContext<CommandSourceStack> context) {
        MinecraftServer server = context.getSource().getServer();
        ClaimManager claims = ClaimManager.get(server);
        Collection<ClaimedChunk> allClaims = claims.getAllClaims();
        long forceLoadedCount = allClaims.stream().filter(ClaimedChunk::forceLoaded).count();
        sendSuccess(context.getSource(), Component.translatable(
            "commands.bonded_peaks.claim.admin.info.summary",
            allClaims.size(),
            forceLoadedCount
        ));
        ServerPlayer player = context.getSource().getPlayer();
        if (player != null) {
            boolean bypass = claims.isAdminBypass(player.getUUID());
            sendSuccess(context.getSource(), Component.translatable(
                bypass ? "commands.bonded_peaks.claim.admin.bypass.on" : "commands.bonded_peaks.claim.admin.bypass.off"
            ));
            ClaimedChunk current = claims.getClaim(new ChunkDimPos(player.level().dimension(), player.chunkPosition()));
            if (current != null) {
                TeamClaimSettings settings = claims.getSettings(current.teamKey());
                sendSuccess(context.getSource(), Component.translatable(
                    "commands.bonded_peaks.claim.admin.info.chunk",
                    current.pos().dimensionId(),
                    current.pos().x(),
                    current.pos().z(),
                    claims.resolveTeamDisplayName(current.teamKey()),
                    settings.getExtraClaimChunks(),
                    settings.getExtraForceLoadChunks()
                ));
            }
        }
        return 1;
    }

    private static int setTeamColor(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        String raw = StringArgumentType.getString(context, "hex");
        Integer parsed = parseHexColor(raw);
        if (parsed == null) {
            context.getSource().sendFailure(Component.translatable("commands.bonded_peaks.color.invalid", raw));
            return 0;
        }
        TeamManager teams = TeamManager.get(context.getSource().getServer());
        try {
            Team team = teams.setTeamColor(new GameProfile(player.getUUID(), player.getGameProfile().getName()), parsed);
            String formattedHex = formatHexColor(team.getColor());
            sendSuccess(context.getSource(), Component.translatable(
                "commands.bonded_peaks.color.success",
                team.getName(),
                Component.literal(formattedHex).withColor(team.getColor())
            ));
            return 1;
        } catch (TeamException exception) {
            context.getSource().sendFailure(exception.toComponent());
            return 0;
        }
    }

    static @Nullable Integer parseHexColor(String raw) {
        String trimmed = raw.trim();
        String digits = trimmed.startsWith("#") ? trimmed.substring(1) : trimmed;
        if (digits.length() != 6) {
            return null;
        }
        for (int i = 0; i < digits.length(); i++) {
            if (Character.digit(digits.charAt(i), 16) < 0) {
                return null;
            }
        }
        return Integer.parseInt(digits, 16) & 0xFFFFFF;
    }

    static String formatHexColor(int colorRgb) {
        return String.format(Locale.ROOT, "#%06X", colorRgb & 0xFFFFFF);
    }

    private static List<ChunkPos> collectSquare(ChunkPos center, int radius) {
        int side = radius * 2 + 1;
        List<ChunkPos> chunks = new ArrayList<>(side * side);
        for (int dz = -radius; dz <= radius; dz++) {
            for (int dx = -radius; dx <= radius; dx++) {
                chunks.add(new ChunkPos(center.x + dx, center.z + dz));
            }
        }
        return chunks;
    }

    private static GameProfile resolveSingleProfile(CommandContext<CommandSourceStack> context, String argumentName)
        throws TeamException {
        try {
            Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(context, argumentName);
            return TeamManager.singleProfile(profiles);
        } catch (TeamException exception) {
            throw exception;
        } catch (CommandSyntaxException exception) {
            throw new TeamException("commands.bonded_peaks.player.not_found");
        }
    }

    private static void sendSuccess(CommandSourceStack source, Component component) {
        source.sendSuccess(() -> component, false);
    }
}
