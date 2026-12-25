package dev.dubhe.bonded.data.lang;

import dev.dubhe.bonded.BondedPeaks;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.common.data.LanguageProvider;

public class BondedPeaksLangProvider extends LanguageProvider {
    public BondedPeaksLangProvider(PackOutput output) {
        super(output.withModId(BondedPeaks.MOD_ID), "en_us");
    }

    @Override
    protected void addTranslations() {
        this.add(
            "commands.bonded_peaks.help.1",
            "Bonded Peaks commands: create, invite, accept, leave, disband, confirm, kick, transfer, list, info, chat, claim, unclaim, forceload, unforceload, color."
        );
        this.add("commands.bonded_peaks.help.2", "Use /bondedpeaks chat <message...> for team chat, or the shortcut /bp <message...>.");
        this.add("commands.bonded_peaks.help.3", "Team names may only contain letters or digits, up to 12 characters.");
        this.add("commands.bonded_peaks.create.success", "Sworn by mountains and rivers, team \"%s\" is now formed.");
        this.add("commands.bonded_peaks.create.duplicate", "The team name \"%s\" is already taken.");
        this.add("commands.bonded_peaks.create.invalid_blank", "Team name cannot be empty.");
        this.add("commands.bonded_peaks.create.invalid_length", "Team name must be at most 12 characters long.");
        this.add("commands.bonded_peaks.create.invalid_characters", "Team name may only contain letters and digits.");
        this.add("commands.bonded_peaks.invite.sent", "The invitation has been sent to %s.");
        this.add("commands.bonded_peaks.invite.received", "%s invites you to join team \"%s\". Use /bondedpeaks accept within 60 seconds.");
        this.add("commands.bonded_peaks.invite.self", "You cannot invite yourself.");
        this.add("commands.bonded_peaks.accept.success", "The bond is forged. You joined \"%s\".");
        this.add("commands.bonded_peaks.accept.none", "There is no active invitation to accept.");
        this.add("commands.bonded_peaks.accept.not_found", "No matching invitation from that player was found.");
        this.add("commands.bonded_peaks.accept.invalidated", "That invitation is no longer valid. Ask for a new one.");
        this.add("commands.bonded_peaks.leave.success", "You have left \"%s\".");
        this.add("commands.bonded_peaks.leave.owner_forbidden", "The owner must transfer leadership or disband the team before leaving.");
        this.add("commands.bonded_peaks.disband.pending", "The oath is not broken lightly. Type /bondedpeaks confirm to disband.");
        this.add("commands.bonded_peaks.disband.success", "Team \"%s\" has been disbanded.");
        this.add("commands.bonded_peaks.confirm.none", "There is no pending disband confirmation.");
        this.add("commands.bonded_peaks.kick.success", "%s has been removed from \"%s\".");
        this.add("commands.bonded_peaks.kick.received", "You have been removed from team \"%s\".");
        this.add("commands.bonded_peaks.kick.self", "Use leave to leave the team.");
        this.add("commands.bonded_peaks.kick.not_member", "That player is not a member of this team.");
        this.add("commands.bonded_peaks.transfer.success", "Leadership of \"%2$s\" has been transferred to %1$s.");
        this.add("commands.bonded_peaks.transfer.self", "You are already the owner.");
        this.add("commands.bonded_peaks.transfer.not_member", "That player is not a member of this team.");
        this.add("commands.bonded_peaks.list.empty", "There are no teams on this server yet.");
        this.add("commands.bonded_peaks.list.header", "There are %s teams on this server:");
        this.add("commands.bonded_peaks.list.entry", "- \"%s\": %s members, owner %s");
        this.add("commands.bonded_peaks.info.header", "Team \"%s\" details:");
        this.add("commands.bonded_peaks.info.owner", "Owner: %s");
        this.add("commands.bonded_peaks.info.color", "Color: %s");
        this.add("commands.bonded_peaks.info.count", "Members: %s");
        this.add("commands.bonded_peaks.info.members", "Roster: %s");
        this.add("commands.bonded_peaks.info.claims", "Claimed chunks: %1$s / %2$s");
        this.add("commands.bonded_peaks.info.forceloads", "Force-loaded chunks: %1$s / %2$s");
        this.add("commands.bonded_peaks.info.created_at", "Created at: %s");
        this.add("commands.bonded_peaks.info.not_found", "No team named \"%s\" was found.");
        this.add("commands.bonded_peaks.chat.format", "[Bonded · %1$s] %2$s: %3$s");
        this.add("commands.bonded_peaks.owner_only", "Only the team owner may use this command.");
        this.add("commands.bonded_peaks.team.none", "You are not currently in a team.");
        this.add("commands.bonded_peaks.team.already_in_team.self", "You are already in a team. Leave it before joining another.");
        this.add("commands.bonded_peaks.team.already_in_team.target", "%s is already in a team and cannot be invited.");
        this.add(
            "commands.bonded_peaks.player.not_found",
            "That player could not be found. Only players known to the server can be targeted."
        );
        this.add("commands.bonded_peaks.player.multiple", "Please target exactly one player.");
        this.add("commands.bonded_peaks.member.joined", "%s joined \"%s\".");
        this.add("commands.bonded_peaks.member.left", "%s left \"%s\".");
        this.add("commands.bonded_peaks.member.kicked", "%s was removed from \"%s\".");
        this.add("commands.bonded_peaks.claim.already_claimed_other", "This chunk is already claimed by team \"%s\".");
        this.add("commands.bonded_peaks.claim.already_claimed_self", "This chunk is already claimed by your team.");
        this.add("commands.bonded_peaks.claim.already_forceloaded", "This chunk is already force-loaded.");
        this.add("commands.bonded_peaks.claim.chunk_not_loaded", "This chunk must be loaded before it can be claimed.");
        this.add("commands.bonded_peaks.claim.dimension_blacklisted", "Chunk claiming is disabled in dimension %s.");
        this.add("commands.bonded_peaks.claim.disabled", "Chunk claiming is disabled on this server.");
        this.add("commands.bonded_peaks.claim.empty_selection", "Select at least one chunk.");
        this.add("commands.bonded_peaks.claim.forceload_disabled", "Force-loading claimed chunks is disabled on this server.");
        this.add("commands.bonded_peaks.claim.forceload_limit_reached", "Force-load limit reached (%1$s / %2$s).");
        this.add("commands.bonded_peaks.claim.forceload_requires_claim", "You must claim a chunk before force-loading it.");
        this.add("commands.bonded_peaks.claim.limit_reached", "Claim limit reached (%1$s / %2$s).");
        this.add("commands.bonded_peaks.claim.member_claim_disabled", "Only the team owner may manage claims on this server.");
        this.add("commands.bonded_peaks.claim.no_team", "You must belong to a team to manage claims.");
        this.add("commands.bonded_peaks.claim.not_claimed", "No matching claimed chunk was found.");
        this.add("commands.bonded_peaks.claim.not_forceloaded", "This chunk is not force-loaded.");
        this.add("commands.bonded_peaks.claim.not_owner", "This chunk belongs to team \"%s\".");
        this.add("commands.bonded_peaks.claim.protected", "This area is protected by team \"%s\".");
        this.add("commands.bonded_peaks.claim.spawn_protected", "You cannot claim chunks inside spawn protection.");
        this.add("commands.bonded_peaks.claim.too_far", "That chunk is too far away (maximum radius: %s chunks).");
        this.add("commands.bonded_peaks.claim.success", "Claimed %s chunk(s).");
        this.add("commands.bonded_peaks.claim.success_partial", "Claimed %1$s chunk(s) (%2$s skipped).");
        this.add("commands.bonded_peaks.unclaim.success", "Unclaimed %s chunk(s).");
        this.add("commands.bonded_peaks.unclaim.success_partial", "Unclaimed %1$s chunk(s) (%2$s skipped).");
        this.add("commands.bonded_peaks.unclaim.all.success", "Unclaimed all %s chunk(s) across all dimensions.");
        this.add("commands.bonded_peaks.forceload.success", "Force-loaded %s chunk(s).");
        this.add("commands.bonded_peaks.forceload.success_partial", "Force-loaded %1$s chunk(s) (%2$s skipped).");
        this.add("commands.bonded_peaks.unforceload.success", "Removed force-loading from %s chunk(s).");
        this.add("commands.bonded_peaks.unforceload.success_partial", "Removed force-loading from %1$s chunk(s) (%2$s skipped).");
        this.add("commands.bonded_peaks.unforceload.all.success", "Removed force-loading from all %s chunk(s).");
        this.add("commands.bonded_peaks.claim.value.yes", "Yes");
        this.add("commands.bonded_peaks.claim.value.no", "No");
        this.add("commands.bonded_peaks.claim.info.unclaimed", "Chunk (%2$s, %3$s) in %1$s is unclaimed.");
        this.add("commands.bonded_peaks.claim.info.header", "Chunk (%2$s, %3$s) in %1$s:");
        this.add("commands.bonded_peaks.claim.info.owner", "Owner: %s");
        this.add("commands.bonded_peaks.claim.info.forceloaded", "Force-loaded: %s");
        this.add(
            "commands.bonded_peaks.claim.list.header",
            "Team \"%1$s\" claims: %2$s / %3$s (force-loaded: %4$s / %5$s)"
        );
        this.add("commands.bonded_peaks.claim.list.empty", "Your team has not claimed any chunks yet.");
        this.add("commands.bonded_peaks.claim.list.entry", "- %1$s (%2$s, %3$s)");
        this.add("commands.bonded_peaks.claim.list.entry_forceloaded", "- %1$s (%2$s, %3$s) [force-loaded]");
        this.add("commands.bonded_peaks.claim.list.truncated", "... and %s more chunk(s).");
        this.add("commands.bonded_peaks.claim.map.header", "Claim map centered at chunk (%1$s, %2$s) [N ↑]:");
        this.add("commands.bonded_peaks.claim.map.legend", "+ Current  ■ Claimed  ★ Force-loaded  · Unclaimed  (N ↑)");
        this.add("commands.bonded_peaks.claim.map.tooltip.unclaimed", "Chunk (%1$s, %2$s)\nUnclaimed");
        this.add("commands.bonded_peaks.claim.map.tooltip.claimed", "Chunk (%1$s, %2$s)\nOwner: %3$s");
        this.add(
            "commands.bonded_peaks.claim.map.tooltip.forceloaded",
            "Chunk (%1$s, %2$s)\nOwner: %3$s\nForce-loaded: Yes"
        );
        this.add("commands.bonded_peaks.claim.trust.success", "%1$s is now trusted in team \"%2$s\" claims.");
        this.add("commands.bonded_peaks.claim.untrust.success", "%1$s is no longer trusted in team \"%2$s\" claims.");
        this.add("commands.bonded_peaks.claim.trusted.empty", "Your team has no trusted players.");
        this.add("commands.bonded_peaks.claim.trusted.list", "Trusted players: %s");
        this.add("commands.bonded_peaks.claim.setting.header", "Claim settings for \"%s\":");
        this.add("commands.bonded_peaks.claim.setting.entry", "- %1$s: %2$s");
        this.add("commands.bonded_peaks.claim.setting.updated", "Updated claim setting %1$s to %2$s.");
        this.add("commands.bonded_peaks.claim.setting.invalid_key", "Unknown claim setting: %s");
        this.add("commands.bonded_peaks.claim.setting.invalid_value", "Invalid value \"%2$s\" for setting %1$s.");
        this.add("commands.bonded_peaks.claim.admin.bypass.on", "Admin claim bypass enabled.");
        this.add("commands.bonded_peaks.claim.admin.bypass.off", "Admin claim bypass disabled.");
        this.add(
            "commands.bonded_peaks.claim.admin.unclaim_team.success",
            "Admin unclaimed %2$s chunk(s) from team \"%1$s\"."
        );
        this.add(
            "commands.bonded_peaks.claim.admin.extra_claims.success",
            "Set extra claim quota for team \"%1$s\" to %2$s."
        );
        this.add(
            "commands.bonded_peaks.claim.admin.extra_forceloads.success",
            "Set extra force-load quota for team \"%1$s\" to %2$s."
        );
        this.add(
            "commands.bonded_peaks.claim.admin.info.summary",
            "Server claims: %1$s total, %2$s force-loaded."
        );
        this.add(
            "commands.bonded_peaks.claim.admin.info.chunk",
            "Chunk (%2$s, %3$s) in %1$s: owner \"%4$s\" (extra claims: %5$s, extra force-loads: %6$s)."
        );
        this.add("commands.bonded_peaks.color.invalid", "Invalid hex color \"%s\". Use #RRGGBB.");
        this.add("commands.bonded_peaks.color.success", "Updated color of team \"%1$s\" to %2$s.");
        this.add("key.category.bonded_peaks.team", "Bonded Peaks");
        this.add("key.bonded_peaks.open", "Open team");
        this.add("screen.bonded_peaks.title", "Bonded Peaks");
        this.add("screen.bonded_peaks.inventory_button", "Open team");
        this.add("screen.bonded_peaks.tagline", "Together, beyond the peaks");
        this.add("screen.bonded_peaks.team_name", "%s");
        this.add("screen.bonded_peaks.member_name", "%s");
        this.add("screen.bonded_peaks.summary", "%1$s online / %2$s members");
        this.add("screen.bonded_peaks.members", "Members");
        this.add("screen.bonded_peaks.permissions", "Permissions");
        this.add("screen.bonded_peaks.chat", "Team chat");
        this.add("screen.bonded_peaks.invitations", "Invitations");
        this.add("screen.bonded_peaks.claim_summary", "Claimed %1$s/%2$s · Force-loaded %3$s/%4$s");
        this.add("screen.bonded_peaks.perm_header", "Claim Permissions");
        this.add("screen.bonded_peaks.owner_only_hint", "Owner only");
        this.add("screen.bonded_peaks.trusted_header", "Trusted Players (%s)");
        this.add("screen.bonded_peaks.trust", "Trust player");
        this.add("screen.bonded_peaks.trust_description", "Grant a player trusted access to your team's claimed chunks.");
        this.add("screen.bonded_peaks.untrust", "Remove trust");
        this.add("screen.bonded_peaks.untrust_tooltip", "Remove %s from trusted players");
        this.add("screen.bonded_peaks.no_trusted", "No trusted players yet. Trusted players can access claims where permission is set to Trusted.");
        this.add("screen.bonded_peaks.access.team", "Team Only");
        this.add("screen.bonded_peaks.access.trusted", "Trusted");
        this.add("screen.bonded_peaks.access.public", "Public");
        this.add("screen.bonded_peaks.toggle.on", "Allowed");
        this.add("screen.bonded_peaks.toggle.off", "Blocked");
        this.add("screen.bonded_peaks.perm.click_hint", "Click to change");
        this.add("screen.bonded_peaks.perm.status_owner", "Click any button to change claim permissions");
        this.add("screen.bonded_peaks.invites_status", "Select an invitation to view details");
        this.add("screen.bonded_peaks.no_online_candidates", "No other online players available. You may type a known player's name above.");
        this.add("screen.bonded_peaks.perm.block_edit", "Block Editing");
        this.add("screen.bonded_peaks.perm.block_edit.desc", "Controls who can break, place, trample farmland, or use buckets and flint & steel inside claimed chunks.");
        this.add("screen.bonded_peaks.perm.block_interact", "Block Interaction");
        this.add("screen.bonded_peaks.perm.block_interact.desc", "Controls who can right-click blocks such as containers, doors, buttons, and workstations.");
        this.add("screen.bonded_peaks.perm.entity_interact", "Entity Interaction");
        this.add("screen.bonded_peaks.perm.entity_interact.desc", "Controls who can right-click non-hostile entities such as villagers, mounts, and item frames.");
        this.add("screen.bonded_peaks.perm.entity_attack", "Entity Attack");
        this.add("screen.bonded_peaks.perm.entity_attack.desc", "Controls who can damage passive mobs and non-living entities such as armor stands, boats, and item frames.");
        this.add("screen.bonded_peaks.perm.explosions", "Explosions");
        this.add("screen.bonded_peaks.perm.explosions.desc", "Allow explosions to break blocks and harm protected entities inside claimed chunks.");
        this.add("screen.bonded_peaks.perm.mob_griefing", "Mob Griefing");
        this.add("screen.bonded_peaks.perm.mob_griefing.desc", "Allow mobs (such as creepers, endermen, and villagers) to modify blocks inside claimed chunks.");
        this.add("screen.bonded_peaks.perm.fake_players", "Allow All Fake Players");
        this.add("screen.bonded_peaks.perm.fake_players.desc", "Allow all automated fake players and machines to act inside claimed chunks regardless of owner.");
        this.add("screen.bonded_peaks.perm.fake_players_by_id", "Fake Players by ID");
        this.add("screen.bonded_peaks.perm.fake_players_by_id.desc", "Allow fake players whose UUID matches a team member or trusted player (following access modes).");
        this.add("screen.bonded_peaks.perm.pvp", "Allow PvP");
        this.add("screen.bonded_peaks.perm.pvp.desc", "Allow players to damage each other inside claimed chunks.");
        this.add("screen.bonded_peaks.close", "Close");
        this.add("screen.bonded_peaks.cancel", "Cancel");
        this.add("screen.bonded_peaks.create", "Create team");
        this.add("screen.bonded_peaks.invite", "Invite player");
        this.add("screen.bonded_peaks.accept", "Join team");
        this.add("screen.bonded_peaks.transfer", "Transfer leadership");
        this.add("screen.bonded_peaks.kick", "Remove member");
        this.add("screen.bonded_peaks.leave", "Leave team");
        this.add("screen.bonded_peaks.disband", "Disband team");
        this.add("screen.bonded_peaks.owner", "Team owner");
        this.add("screen.bonded_peaks.member", "Member");
        this.add("screen.bonded_peaks.online", "Online");
        this.add("screen.bonded_peaks.offline", "Offline");
        this.add("screen.bonded_peaks.loading", "Loading your team...");
        this.add("screen.bonded_peaks.unsupported", "This server does not support the Bonded Peaks team interface.");
        this.add("screen.bonded_peaks.ready", "Select a member to view details");
        this.add("screen.bonded_peaks.pending", "Waiting for the server...");
        this.add("screen.bonded_peaks.done", "Action completed");
        this.add("screen.bonded_peaks.busy", "Please wait a moment before trying again.");
        this.add("screen.bonded_peaks.changed", "Your team has changed. Reopen this action.");
        this.add("screen.bonded_peaks.invalid_action", "This action could not be processed. Check the player or team name.");
        this.add("screen.bonded_peaks.waiting", "The server has not replied. Check your connection.");
        this.add("screen.bonded_peaks.no_team", "Your journey starts here");
        this.add("screen.bonded_peaks.create_hint", "Create a team or accept an invitation.");
        this.add("screen.bonded_peaks.no_invites", "No active invitations. Ask a team owner to invite you.");
        this.add("screen.bonded_peaks.invited_by", "From %s");
        this.add("screen.bonded_peaks.expires", "Expires in %s seconds");
        this.add("screen.bonded_peaks.chat_hint", "Message your team...");
        this.add("screen.bonded_peaks.chat_empty", "Team messages received during this connection appear here.");
        this.add("screen.bonded_peaks.send", "Send");
        this.add("screen.bonded_peaks.name_hint", "Team name");
        this.add("screen.bonded_peaks.player_hint", "Player name");
        this.add("screen.bonded_peaks.create_description", "Enter up to 12 letters or digits for your team name.");
        this.add("screen.bonded_peaks.invite_description", "Select an online player or enter a known player's name.");
        this.add("screen.bonded_peaks.transfer_description", "Transfer leadership of %1$s to %2$s? You will become a member.");
        this.add("screen.bonded_peaks.kick_description", "Remove %2$s from %1$s? A new invitation will be required to rejoin.");
        this.add("screen.bonded_peaks.leave_description", "Leave %1$s? You will need a new invitation to rejoin.");
        this.add("screen.bonded_peaks.disband_description", "Disband %1$s? All members will leave and pending invitations will expire.");
        this.add("screen.bonded_peaks.claim_map", "Claim Map");
        this.add("screen.bonded_peaks.claim_mode", "Claims");
        this.add(
            "screen.bonded_peaks.claim_help",
            "Left-click/drag: Claim | Shift+Left: Force-load | Right-click/drag: Unclaim | Shift+Right: Unforceload"
        );
        this.add("screen.bonded_peaks.context.claim_chunk", "Claim Chunk");
        this.add("screen.bonded_peaks.context.unclaim_chunk", "Unclaim Chunk");
        this.add("screen.bonded_peaks.context.forceload_chunk", "Force-Load Chunk");
        this.add("screen.bonded_peaks.context.unforceload_chunk", "Unforce-Load Chunk");
        this.add("screen.bonded_peaks.context.admin_unclaim_chunk", "Admin: Unclaim Chunk");
        this.add("screen.bonded_peaks.context.open_claim_mode", "Open Claim Mode");
        this.add("tooltip.bonded_peaks.claim.chunk_count", "Claimed chunks: %s");
        this.add("tooltip.bonded_peaks.claim.forceloaded", "Force-loaded");
    }
}
