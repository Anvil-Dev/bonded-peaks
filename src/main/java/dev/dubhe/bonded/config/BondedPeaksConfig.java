package dev.dubhe.bonded.config;

import dev.anvilcraft.lib.v2.config.BoundedDiscrete;
import dev.anvilcraft.lib.v2.config.CollapsibleObject;
import dev.anvilcraft.lib.v2.config.Comment;
import dev.anvilcraft.lib.v2.config.Config;
import dev.anvilcraft.lib.v2.config.ConfigScreenStyle;
import net.neoforged.fml.config.ModConfig;

import java.util.ArrayList;
import java.util.List;

/** Synced server configuration for Bonded Peaks claiming, protection, and force-loading. */
@Config(name = "bonded_peaks", type = ModConfig.Type.SYNCED, screenStyle = ConfigScreenStyle.SIDEBAR)
public class BondedPeaksConfig {
    @CollapsibleObject
    @Comment("Chunk claiming, protection, and force-loading settings.")
    public Claim claim = new Claim();

    public static class Claim {
        @Comment("Enable team chunk claiming.")
        public boolean enableClaiming = true;

        @Comment("Enable protection rules inside claimed chunks.")
        public boolean enableProtection = true;

        @Comment("Enable team chunk force-loading.")
        public boolean enableForceLoading = true;

        @Comment("Base maximum number of claimed chunks per team.")
        @BoundedDiscrete(min = 0, max = 10000)
        public int maxClaimedChunks = 25;

        @Comment("Additional claimed chunks granted per extra team member beyond the owner.")
        @BoundedDiscrete(min = 0, max = 1000)
        public int extraClaimsPerMember = 10;

        @Comment("Base maximum number of force-loaded chunks per team.")
        @BoundedDiscrete(min = 0, max = 1000)
        public int maxForceLoadedChunks = 5;

        @Comment("Additional force-loaded chunks granted per extra team member beyond the owner.")
        @BoundedDiscrete(min = 0, max = 100)
        public int extraForceLoadsPerMember = 2;

        @Comment("Policy determining when force-loaded chunks remain ticketed.")
        public ForceLoadMode forceLoadMode = ForceLoadMode.DEFAULT;

        @Comment("Minutes to keep chunks force-loaded after the last team member logs out in DEFAULT mode (0 = unload immediately).")
        @BoundedDiscrete(min = 0, max = 1440)
        public int offlineForceLoadTimeoutMinutes = 0;

        @Comment("Allow non-owner team members to claim, unclaim, and toggle force-loading.")
        public boolean allowMembersToClaim = true;

        @Comment("Require target chunks to be currently loaded before a player can claim them.")
        public boolean requireChunkLoadedToClaim = false;

        @Comment("Maximum chunk distance from the player when claiming (0 = unlimited).")
        @BoundedDiscrete(min = 0, max = 256)
        public int maxClaimRadiusFromPlayer = 0;

        @Comment("Radius in chunks around world spawn where non-bypass players cannot claim (0 = disabled).")
        @BoundedDiscrete(min = 0, max = 64)
        public int spawnProtectionRadiusChunks = 0;

        @Comment("Dimension IDs where chunk claiming is disabled (for example, minecraft:the_end).")
        public List<String> claimDimensionBlacklist = new ArrayList<>();

        @Comment("Protect block breaking, placing, trampling, and cross-border pistons inside claimed chunks.")
        public boolean protectBlockEdit = true;

        @Comment("Protect block interaction (containers, doors, buttons, etc.) inside claimed chunks.")
        public boolean protectBlockInteract = true;

        @Comment("Protect entity interaction and damage against non-enemy entities inside claimed chunks.")
        public boolean protectEntityInteract = true;

        @Comment("Prevent explosions from damaging blocks and protected entities inside claimed chunks when team explosions are disabled.")
        public boolean protectExplosions = true;

        @Comment("Prevent mob griefing inside claimed chunks when team mob griefing is disabled.")
        public boolean protectMobGriefing = true;

        @Comment("Protect fluid placement (buckets, flowing fluids) inside claimed chunks.")
        public boolean protectFluidPlacement = true;

        @Comment("Allow server operators to toggle admin bypass mode for claiming and protection.")
        public boolean allowAdminBypass = true;
    }
}
