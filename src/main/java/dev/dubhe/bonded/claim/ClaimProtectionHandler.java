package dev.dubhe.bonded.claim;

import dev.dubhe.bonded.config.BondedPeaksConfig;
import dev.dubhe.bonded.config.BondedPeaksConfigs;
import dev.dubhe.bonded.team.TeamManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.TriState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SolidBucketItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** NeoForge event listeners enforcing claimed chunk protection rules on the server. */
public final class ClaimProtectionHandler {
    private static final long WARNING_COOLDOWN_TICKS = 20L;
    private static final Map<ServerPlayer, Long> LAST_WARNING_TICK = Collections.synchronizedMap(new WeakHashMap<>());

    private ClaimProtectionHandler() {
    }

    public static void register(IEventBus forgeBus) {
        forgeBus.addListener(ClaimProtectionHandler::onBreakBlock);
        forgeBus.addListener(ClaimProtectionHandler::onEntityPlace);
        forgeBus.addListener(ClaimProtectionHandler::onEntityMultiPlace);
        forgeBus.addListener(ClaimProtectionHandler::onFarmlandTrample);
        forgeBus.addListener(ClaimProtectionHandler::onFluidPlace);
        forgeBus.addListener(ClaimProtectionHandler::onRightClickBlock);
        forgeBus.addListener(ClaimProtectionHandler::onLeftClickBlock);
        forgeBus.addListener(ClaimProtectionHandler::onRightClickItem);
        forgeBus.addListener(ClaimProtectionHandler::onEntityInteract);
        forgeBus.addListener(ClaimProtectionHandler::onAttackEntity);
        forgeBus.addListener(ClaimProtectionHandler::onLivingIncomingDamage);
        forgeBus.addListener(ClaimProtectionHandler::onProjectileImpact);
        forgeBus.addListener(ClaimProtectionHandler::onExplosionDetonate);
        forgeBus.addListener(ClaimProtectionHandler::onPistonPre);
        forgeBus.addListener(ClaimProtectionHandler::onMobGriefing);
    }

    private static void onBreakBlock(BreakBlockEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Player player = event.getPlayer();
        ClaimedChunk denied = checkAction(level, event.getPos(), player, ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT);
        if (denied != null) {
            event.setCanceled(true);
            warnDenied(player, level.getServer(), denied);
        }
    }

    private static void onEntityPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (event instanceof BlockEvent.EntityMultiPlaceEvent) {
            return;
        }
        Entity entity = event.getEntity();
        if (entity instanceof Player player) {
            ClaimedChunk denied = checkAction(level, event.getPos(), player, ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT);
            if (denied != null) {
                event.setCanceled(true);
                warnDenied(player, level.getServer(), denied);
            }
        } else if (entity != null) {
            ClaimManager claims = ClaimManager.get(level.getServer());
            ClaimedChunk claim = claims.getClaim(new ChunkDimPos(level.dimension(), ChunkPos.containing(event.getPos())));
            if (!ClaimProtectionEvaluator.canMobGrief(claims, claim)) {
                event.setCanceled(true);
            }
        }
    }

    private static void onEntityMultiPlace(BlockEvent.EntityMultiPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Entity entity = event.getEntity();
        if (entity instanceof Player player) {
            for (BlockSnapshot snapshot : event.getReplacedBlockSnapshots()) {
                ClaimedChunk denied = checkAction(level, snapshot.getPos(), player, ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT);
                if (denied != null) {
                    event.setCanceled(true);
                    warnDenied(player, level.getServer(), denied);
                    return;
                }
            }
            ClaimedChunk denied = checkAction(level, event.getPos(), player, ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT);
            if (denied != null) {
                event.setCanceled(true);
                warnDenied(player, level.getServer(), denied);
            }
        }
    }

    private static void onFarmlandTrample(BlockEvent.FarmlandTrampleEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Entity entity = event.getEntity();
        if (entity instanceof Player player) {
            ClaimedChunk denied = checkAction(level, event.getPos(), player, ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT);
            if (denied != null) {
                event.setCanceled(true);
                warnDenied(player, level.getServer(), denied);
            }
        } else {
            ClaimManager claims = ClaimManager.get(level.getServer());
            ClaimedChunk claim = claims.getClaim(new ChunkDimPos(level.dimension(), ChunkPos.containing(event.getPos())));
            if (!ClaimProtectionEvaluator.canMobGrief(claims, claim)) {
                event.setCanceled(true);
            }
        }
    }

    private static void onFluidPlace(BlockEvent.FluidPlaceBlockEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BondedPeaksConfig.Claim cfg = BondedPeaksConfigs.get().claim;
        if (!cfg.enableProtection || !cfg.protectFluidPlacement) {
            return;
        }
        ClaimManager claims = ClaimManager.get(level.getServer());
        ClaimedChunk targetClaim = claims.getClaim(new ChunkDimPos(level.dimension(), ChunkPos.containing(event.getPos())));
        if (targetClaim == null) {
            return;
        }
        ClaimedChunk sourceClaim = claims.getClaim(new ChunkDimPos(level.dimension(), ChunkPos.containing(event.getLiquidPos())));
        if (sourceClaim == null || !sourceClaim.teamKey().equals(targetClaim.teamKey())) {
            event.setCanceled(true);
        }
    }

    private static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Player player = event.getEntity();
        BlockPos pos = event.getPos();
        ItemStack stack = event.getItemStack();
        BondedPeaksConfig.Claim cfg = BondedPeaksConfigs.get().claim;

        if (!stack.isEmpty()) {
            Item item = stack.getItem();
            if (item instanceof BucketItem bucket) {
                if (cfg.enableProtection && cfg.protectFluidPlacement) {
                    BlockPos targetPos = bucket.getContent() == Fluids.EMPTY || event.getFace() == null
                        ? pos
                        : pos.relative(event.getFace());
                    ClaimedChunk denied = checkAction(level, pos, player, ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT);
                    if (denied == null && !targetPos.equals(pos)) {
                        denied = checkAction(level, targetPos, player, ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT);
                    }
                    if (denied != null) {
                        cancelRightClickBlock(event);
                        warnDenied(player, level.getServer(), denied);
                        return;
                    }
                }
            } else if (item instanceof SolidBucketItem || item instanceof FlintAndSteelItem || item instanceof SpawnEggItem) {
                BlockPos targetPos = event.getFace() == null ? pos : pos.relative(event.getFace());
                ClaimedChunk denied = checkAction(level, targetPos, player, ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT);
                if (denied == null && !targetPos.equals(pos)) {
                    denied = checkAction(level, pos, player, ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT);
                }
                if (denied != null) {
                    cancelRightClickBlock(event);
                    warnDenied(player, level.getServer(), denied);
                    return;
                }
            }
        }

        ClaimedChunk denied = checkAction(level, pos, player, ClaimProtectionEvaluator.ProtectionAction.BLOCK_INTERACT);
        if (denied != null) {
            cancelRightClickBlock(event);
            warnDenied(player, level.getServer(), denied);
        }
    }

    private static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Player player = event.getEntity();
        ClaimedChunk denied = checkAction(level, event.getPos(), player, ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT);
        if (denied != null) {
            event.setUseBlock(TriState.FALSE);
            event.setUseItem(TriState.FALSE);
            event.setCanceled(true);
            warnDenied(player, level.getServer(), denied);
        }
    }

    private static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty()) {
            return;
        }
        Item item = stack.getItem();
        BondedPeaksConfig.Claim cfg = BondedPeaksConfigs.get().claim;
        Player player = event.getEntity();

        if (item instanceof BucketItem bucket) {
            if (!cfg.enableProtection || !cfg.protectFluidPlacement) {
                return;
            }
            BlockHitResult hit = Item.getPlayerPOVHitResult(
                level,
                player,
                bucket.getContent() == Fluids.EMPTY ? ClipContext.Fluid.SOURCE_ONLY : ClipContext.Fluid.NONE
            );
            if (hit.getType() != HitResult.Type.BLOCK) {
                return;
            }
            BlockPos targetPos = bucket.getContent() == Fluids.EMPTY
                ? hit.getBlockPos()
                : hit.getBlockPos().relative(hit.getDirection());
            ClaimedChunk denied = checkAction(level, targetPos, player, ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT);
            if (denied != null) {
                event.setCanceled(true);
                warnDenied(player, level.getServer(), denied);
            }
        } else if (item instanceof SpawnEggItem) {
            BlockHitResult hit = Item.getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
            if (hit.getType() != HitResult.Type.BLOCK) {
                return;
            }
            BlockPos targetPos = hit.getBlockPos().relative(hit.getDirection());
            ClaimedChunk denied = checkAction(level, targetPos, player, ClaimProtectionEvaluator.ProtectionAction.BLOCK_EDIT);
            if (denied != null) {
                event.setCanceled(true);
                warnDenied(player, level.getServer(), denied);
            }
        }
    }

    private static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Entity target = event.getTarget();
        if (target instanceof Enemy || target instanceof Player) {
            return;
        }
        Player player = event.getEntity();
        ClaimedChunk denied = checkAction(level, target.blockPosition(), player, ClaimProtectionEvaluator.ProtectionAction.ENTITY_INTERACT);
        if (denied != null) {
            event.setCanceled(true);
            warnDenied(player, level.getServer(), denied);
        }
    }

    private static void onAttackEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        Entity target = event.getTarget();
        ClaimedChunk denied = checkEntityDamage(level, target, player);
        if (denied != null) {
            event.setCanceled(true);
            warnDenied(player, level.getServer(), denied);
        }
    }

    private static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        Entity target = event.getEntity();
        if (!(target.level() instanceof ServerLevel level)) {
            return;
        }
        Player attacker = resolvePlayerAttacker(event.getSource().getEntity(), event.getSource().getDirectEntity());
        if (attacker == null || attacker == target) {
            return;
        }
        ClaimedChunk denied = checkEntityDamage(level, target, attacker);
        if (denied != null) {
            event.setCanceled(true);
            warnDenied(attacker, level.getServer(), denied);
        }
    }

    private static void onProjectileImpact(ProjectileImpactEvent event) {
        Projectile projectile = event.getProjectile();
        if (!(projectile.level() instanceof ServerLevel level)) {
            return;
        }
        if (!(projectile.getOwner() instanceof Player owner)) {
            return;
        }
        if (!(event.getRayTraceResult() instanceof EntityHitResult entityHit)) {
            return;
        }
        Entity target = entityHit.getEntity();
        if (target == owner) {
            return;
        }
        ClaimedChunk denied = checkEntityDamage(level, target, owner);
        if (denied != null) {
            event.setCanceled(true);
            warnDenied(owner, level.getServer(), denied);
        }
    }

    private static void onExplosionDetonate(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BondedPeaksConfig.Claim cfg = BondedPeaksConfigs.get().claim;
        if (!cfg.enableProtection || !cfg.protectExplosions) {
            return;
        }
        ClaimManager claims = ClaimManager.get(level.getServer());
        event.getAffectedBlocks().removeIf(pos ->
            !ClaimProtectionEvaluator.canExplode(claims, claims.getClaim(new ChunkDimPos(level.dimension(), ChunkPos.containing(pos))))
        );
        event.getAffectedEntities().removeIf(entity -> {
            if (entity instanceof Enemy || entity instanceof Player) {
                return false;
            }
            ClaimedChunk claim = claims.getClaim(new ChunkDimPos(level.dimension(), entity.chunkPosition()));
            return !ClaimProtectionEvaluator.canExplode(claims, claim);
        });
    }

    private static void onPistonPre(PistonEvent.Pre event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BondedPeaksConfig.Claim cfg = BondedPeaksConfigs.get().claim;
        if (!cfg.enableProtection || !cfg.protectBlockEdit) {
            return;
        }
        ClaimManager claims = ClaimManager.get(level.getServer());
        ChunkPos pistonChunk = ChunkPos.containing(event.getPos());
        Direction dir = event.getDirection();
        Direction moveDir = event.getPistonMoveType() == PistonEvent.PistonMoveType.EXTEND ? dir : dir.getOpposite();
        Set<ChunkPos> affectedChunks = new LinkedHashSet<>();
        affectedChunks.add(ChunkPos.containing(event.getFaceOffsetPos()));

        PistonStructureResolver resolver = event.getStructureHelper();
        if (resolver != null && resolver.resolve()) {
            for (BlockPos pos : resolver.getToPush()) {
                affectedChunks.add(ChunkPos.containing(pos));
                affectedChunks.add(ChunkPos.containing(pos.relative(moveDir)));
            }
            for (BlockPos pos : resolver.getToDestroy()) {
                affectedChunks.add(ChunkPos.containing(pos));
            }
        }

        if (!ClaimProtectionEvaluator.canPistonMove(claims, level.dimension(), pistonChunk, affectedChunks)) {
            event.setCanceled(true);
        }
    }

    private static void onMobGriefing(EntityMobGriefingEvent event) {
        Entity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        ClaimManager claims = ClaimManager.get(level.getServer());
        ClaimedChunk claim = claims.getClaim(new ChunkDimPos(level.dimension(), entity.chunkPosition()));
        if (!ClaimProtectionEvaluator.canMobGrief(claims, claim)) {
            event.setCanGrief(false);
        }
    }

    private static @org.jspecify.annotations.Nullable ClaimedChunk checkAction(
        ServerLevel level,
        BlockPos pos,
        Player player,
        ClaimProtectionEvaluator.ProtectionAction action
    ) {
        ClaimManager claims = ClaimManager.get(level.getServer());
        TeamManager teams = TeamManager.get(level.getServer());
        ClaimedChunk claim = claims.getClaim(new ChunkDimPos(level.dimension(), ChunkPos.containing(pos)));
        boolean bypass = claims.isAdminBypass(player.getUUID());
        boolean allowed = ClaimProtectionEvaluator.canAct(claims, teams, claim, player.getUUID(), isFake(player), bypass, action);
        return allowed ? null : claim;
    }

    private static @org.jspecify.annotations.Nullable ClaimedChunk checkEntityDamage(
        ServerLevel level,
        Entity target,
        Player attacker
    ) {
        ClaimManager claims = ClaimManager.get(level.getServer());
        TeamManager teams = TeamManager.get(level.getServer());
        ClaimedChunk claim = claims.getClaim(new ChunkDimPos(level.dimension(), target.chunkPosition()));
        if (claim == null) {
            return null;
        }
        boolean bypass = claims.isAdminBypass(attacker.getUUID());
        if (target instanceof Player) {
            return ClaimProtectionEvaluator.canPvp(claims, claim, bypass) ? null : claim;
        }
        if (target instanceof Enemy) {
            return null;
        }
        boolean allowed = ClaimProtectionEvaluator.canAct(
            claims,
            teams,
            claim,
            attacker.getUUID(),
            isFake(attacker),
            bypass,
            ClaimProtectionEvaluator.ProtectionAction.ENTITY_ATTACK
        );
        return allowed ? null : claim;
    }

    private static @org.jspecify.annotations.Nullable Player resolvePlayerAttacker(
        @org.jspecify.annotations.Nullable Entity sourceEntity,
        @org.jspecify.annotations.Nullable Entity directEntity
    ) {
        if (sourceEntity instanceof Player player) {
            return player;
        }
        if (directEntity instanceof Projectile projectile && projectile.getOwner() instanceof Player owner) {
            return owner;
        }
        return null;
    }

    private static boolean isFake(Player player) {
        return player instanceof FakePlayer || player.isFakePlayer();
    }

    private static void cancelRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        event.setUseBlock(TriState.FALSE);
        event.setUseItem(TriState.FALSE);
        event.setCanceled(true);
    }

    private static void warnDenied(Player player, MinecraftServer server, ClaimedChunk claim) {
        if (!(player instanceof ServerPlayer serverPlayer) || isFake(player)) {
            return;
        }
        long tick = server.getTickCount();
        Long previous = LAST_WARNING_TICK.get(serverPlayer);
        if (previous != null && tick >= previous && tick - previous < WARNING_COOLDOWN_TICKS) {
            return;
        }
        LAST_WARNING_TICK.put(serverPlayer, tick);
        String teamName = ClaimManager.get(server).resolveTeamDisplayName(claim.teamKey());
        serverPlayer.sendOverlayMessage(Component.translatable("commands.bonded_peaks.claim.protected", teamName));
    }
}
