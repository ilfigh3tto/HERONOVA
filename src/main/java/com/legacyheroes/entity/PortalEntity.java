package com.legacyheroes.entity;

import com.legacyheroes.hero.ForgeScene;
import com.legacyheroes.hero.Hero;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.hero.SpaceTravel;
import com.legacyheroes.network.ModNetwork;
import com.legacyheroes.network.PortalEntitiesPacket;
import com.legacyheroes.network.PortalViewPacket;
import com.legacyheroes.registry.ModEntities;
import com.legacyheroes.registry.ModSounds;
import com.legacyheroes.util.BeamTrace;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.PortalInfo;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.ITeleporter;

/**
 * Il portale di Doctor Strange: due aperture collegate, attraversabili in entrambi i versi da chiunque.
 * Chi lo guarda vede davvero l'altra parte. Resta aperto finché chi l'ha evocato non lo richiude, e si può scagliare contro un nemico.
 */
public class PortalEntity extends Entity {
    public static final double RADIUS = 1.35;
    /** Anche dimenticato aperto, dopo cinque minuti si spegne da solo. */
    private static final int LIFETIME = 6_000;
    private static final int CLOSING_TICKS = 12;
    private static final int COOLDOWN = 30;
    private static final int CHASE_LIMIT = 200;
    private static final double CHASE_SPEED = 0.95;
    private static final String LAST_TRIP = "legacyheroes_portal_trip";
    private static final EntityDataAccessor<Integer> LIFE = SynchedEntityData.defineId(PortalEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> DESTINATION = SynchedEntityData.defineId(PortalEntity.class, EntityDataSerializers.STRING);
    private static final Map<UUID, List<PortalEntity>> OPEN = new HashMap<>();

    private PortalEntity twin;
    private UUID owner;
    private ServerPlayer launcher;
    private int prey;
    private int chaseTicks;
    private final Set<ServerPlayer> watchers = new HashSet<>();
    private final Set<ServerPlayer> viewers = new HashSet<>();
    private PortalViewPacket lastView;
    private boolean hadEntities;

    public PortalEntity(EntityType<? extends PortalEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    /** Apre la porta davanti a chi la evoca e la sua gemella alla meta; quella di prima si chiude. */
    public static PortalEntity open(ServerPlayer caster, ServerLevel targetLevel, Vec3 target) {
        close(caster);
        Vec3 forward = Vec3.directionFromRotation(0.0F, caster.getYRot());
        Vec3 position = caster.position().add(forward.scale(2.6)).add(0.0, 0.05, 0.0);
        PortalEntity near = create(caster.serverLevel(), position, caster.getYRot(), targetLevel);
        PortalEntity far = create(targetLevel, target, caster.getYRot(), caster.serverLevel());
        near.twin = far;
        far.twin = near;
        near.owner = caster.getUUID();
        far.owner = caster.getUUID();
        OPEN.put(caster.getUUID(), List.of(near, far));
        return near;
    }

    private static PortalEntity create(ServerLevel level, Vec3 position, float yaw, ServerLevel targetLevel) {
        PortalEntity portal = new PortalEntity(ModEntities.PORTAL.get(), level);
        portal.entityData.set(DESTINATION, targetLevel.dimension().location().toString());
        portal.moveTo(position.x, position.y, position.z, yaw, 0.0F);
        portal.keepLoaded();
        level.addFreshEntity(portal);
        return portal;
    }

    /** Il pezzo di mondo attorno resta attivo: così dall'altra parte si vede cosa succede davvero. */
    private void keepLoaded() {
        ((ServerLevel) level()).getChunkSource().addRegionTicket(TicketType.PORTAL, new ChunkPos(blockPosition()), 3, blockPosition());
    }

    public static boolean hasOpen(ServerPlayer caster) {
        return OPEN.getOrDefault(caster.getUUID(), List.of()).stream().anyMatch(portal -> !portal.isRemoved() && !portal.isClosing());
    }

    /** Richiude i portali di quel giocatore; false se non ne aveva. */
    public static boolean close(ServerPlayer caster) {
        List<PortalEntity> portals = OPEN.remove(caster.getUUID());
        if (portals == null) {
            return false;
        }
        boolean any = false;
        for (PortalEntity portal : portals) {
            if (!portal.isRemoved() && !portal.isClosing()) {
                portal.startClosing();
                any = true;
            }
        }
        return any;
    }

    /** Scaglia il portale più vicino contro qualcuno: lo insegue e lo spedisce dall'altra parte. */
    public static boolean launch(ServerPlayer caster, LivingEntity target) {
        PortalEntity nearest = OPEN.getOrDefault(caster.getUUID(), List.of()).stream()
                .filter(portal -> portal.level() == caster.level() && !portal.isRemoved() && !portal.isClosing())
                .min(Comparator.comparingDouble(portal -> portal.distanceToSqr(caster))).orElse(null);
        if (nearest == null) {
            return false;
        }
        if (!caster.isAlive() || caster.isSpectator() || target.level() != caster.level() || !BeamTrace.canHit(caster, target)) {
            return false;
        }
        nearest.launcher = caster;
        nearest.prey = target.getId();
        nearest.chaseTicks = 0;
        nearest.playSound(ModSounds.PORTAL.get(), 1.4F, 1.5F);
        return true;
    }

    private boolean isClosing() {
        return entityData.get(LIFE) - tickCount <= CLOSING_TICKS;
    }

    private void startClosing() {
        entityData.set(LIFE, tickCount + CLOSING_TICKS);
        playSound(ModSounds.PORTAL.get(), 0.8F, 0.7F);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(LIFE, LIFETIME);
        entityData.define(DESTINATION, "");
    }

    public String destination() {
        return entityData.get(DESTINATION);
    }

    /** 0 = appena nato o appena sparito, 1 = aperto del tutto. */
    public float openness(float partialTick) {
        float age = tickCount + partialTick;
        float left = entityData.get(LIFE) - age;
        return Math.max(0.0F, Math.min(1.0F, Math.min(age / 16.0F, left / CLOSING_TICKS)));
    }

    // ------------------------------------------------------------ Ogni tick

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        if (tickCount >= entityData.get(LIFE) || twin == null || twin.isRemoved()) {
            List<PortalEntity> pair = OPEN.get(owner);
            if (pair != null && pair.contains(this)) {
                OPEN.remove(owner);
            }
            discard();
            return;
        }
        if (tickCount % 100 == 0) {
            keepLoaded();
        }
        if (tickCount % 24 == 0) {
            playSound(ModSounds.PORTAL_HUM.get(), 0.5F, 1.0F);
        }
        if (isClosing()) {
            return;
        }
        showOtherSide();
        if (prey != 0) {
            chase(level);
        } else if (tickCount >= 12) {
            welcome(level);
        }
    }

    private void welcome(ServerLevel level) {
        Vec3 normal = Vec3.directionFromRotation(0.0F, getYRot());
        for (Entity entity : level.getEntities(this, getBoundingBox().inflate(0.4), candidate -> candidate.isAlive() && !(candidate instanceof PortalEntity)
                && !(candidate instanceof MjolnirEntity hammer && hammer.planted()))) {
            Vec3 offset = entity.getBoundingBox().getCenter().subtract(position().add(0.0, RADIUS, 0.0));
            boolean onPlane = Math.abs(offset.dot(normal)) < 0.5 && offset.lengthSqr() < RADIUS * RADIUS * 1.4;
            if (onPlane && level.getGameTime() - entity.getPersistentData().getLong(LAST_TRIP) > COOLDOWN) {
                transport(entity, offset.dot(normal) <= 0.0 ? 1 : -1);
            }
        }
    }

    /** In volo contro la preda: la porta le viene incontro di faccia, e chi resta sulla traiettoria la attraversa. */
    private void chase(ServerLevel level) {
        ServerPlayer caster = launcher;
        if (caster == null || !caster.isAlive() || caster.isSpectator() || level != caster.level()
                || !(level.getEntity(prey) instanceof LivingEntity target) || !BeamTrace.canHit(caster, target)
                || ++chaseTicks > CHASE_LIMIT) {
            startClosing();
            twin.startClosing();
            launcher = null;
            prey = 0;
            return;
        }
        Vec3 aim = target.position().add(0.0, target.getBbHeight() / 2.0 - RADIUS, 0.0);
        Vec3 path = aim.subtract(position());
        float yaw = (float) (Mth.atan2(-path.x, path.z) * Mth.RAD_TO_DEG);
        setYRot(Mth.rotLerp(0.45F, getYRot(), yaw));
        Vec3 step = path.length() <= CHASE_SPEED ? path : path.normalize().scale(CHASE_SPEED);
        setPos(position().add(step));
        if (path.length() < 1.1) {
            transport(target, 1);
            launcher = null;
            prey = 0;
            entityData.set(LIFE, Math.min(entityData.get(LIFE), tickCount + 50));
            twin.entityData.set(LIFE, Math.min(twin.entityData.get(LIFE), twin.tickCount + 50));
        }
    }

    private void transport(Entity entity, int side) {
        if (entity.getTags().contains(ForgeScene.SMITH_TAG) || entity instanceof net.minecraft.world.entity.Display) {
            return;
        }
        ServerLevel destination = (ServerLevel) twin.level();
        if (entity instanceof ServerPlayer traveler && destination != level() && SpaceTravel.isSpace(destination)) {
            Hero hero = Heroes.wornBy(traveler);
            if (hero != Heroes.DOCTOR_STRANGE && !SpaceTravel.canLeaveAtmosphere(traveler, hero)) {
                traveler.getPersistentData().putLong(LAST_TRIP, level().getGameTime());
                traveler.displayClientMessage(Component.translatable("message.legacyheroes.no_air"), true);
                return;
            }
        }
        Vec3 exit = twin.position().add(Vec3.directionFromRotation(0.0F, twin.getYRot()).scale(0.9 * side)).add(0.0, 0.05, 0.0);
        level().playSound(null, entity.blockPosition(), ModSounds.PORTAL.get(), SoundSource.PLAYERS, 0.8F, 1.3F);
        entity.getPersistentData().putLong(LAST_TRIP, destination.getGameTime());
        if (entity instanceof ServerPlayer player) {
            player.teleportTo(destination, exit.x, exit.y, exit.z, player.getYRot(), player.getXRot());
            player.resetFallDistance();
        } else if (destination == level()) {
            entity.teleportTo(exit.x, exit.y, exit.z);
        } else {
            Entity arrived = entity.changeDimension(destination, new ITeleporter() {
                @Override
                public PortalInfo getPortalInfo(Entity traveller, ServerLevel level, Function<ServerLevel, PortalInfo> fallback) {
                    return new PortalInfo(exit, traveller.getDeltaMovement(), traveller.getYRot(), traveller.getXRot());
                }

                @Override
                public boolean playTeleportSound(ServerPlayer player, ServerLevel source, ServerLevel level) {
                    return false;
                }
            });
            if (arrived != null) {
                arrived.getPersistentData().putLong(LAST_TRIP, destination.getGameTime());
            }
        }
        destination.playSound(null, BlockPos.containing(exit), ModSounds.PORTAL.get(), SoundSource.PLAYERS, 0.8F, 1.1F);
    }

    // ------------------------------------------------------------ Cosa si vede dall'altra parte

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        watchers.add(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        watchers.remove(player);
        viewers.remove(player);
    }

    private void showOtherSide() {
        if (watchers.isEmpty() || tickCount < 2 || tickCount % 2 != 0) {
            return;
        }
        viewers.removeIf(player -> player.isRemoved() || player.level() != level() || distanceToSqr(player) > 48 * 48);
        ServerLevel far = (ServerLevel) twin.level();
        boolean refresh = viewers.isEmpty() || tickCount % 40 == 0 || (twin.prey == 0 && !lastView.exit().equals(twin.position()));
        boolean newcomer = false;
        for (ServerPlayer player : watchers) {
            if (!player.isRemoved() && player.level() == level() && distanceToSqr(player) <= 48 * 48 && viewers.add(player)) {
                newcomer = true;
                if (lastView != null && !refresh) {
                    ModNetwork.sendTo(player, lastView);
                }
            }
        }
        if (viewers.isEmpty()) {
            lastView = null;
            return;
        }
        if (refresh) {
            PortalViewPacket view = PortalViewPacket.capture(getId(), far, twin.position());
            if (newcomer || !view.equals(lastView) || !view.exit().equals(lastView.exit())) {
                viewers.forEach(player -> ModNetwork.sendTo(player, view));
            }
            lastView = view;
        }
        PortalEntitiesPacket entities = PortalEntitiesPacket.capture(getId(), far, twin.position(), newcomer || !hadEntities || tickCount % 20 == 0);
        if (hadEntities || !entities.entities().isEmpty()) {
            viewers.forEach(player -> ModNetwork.sendTo(player, entities));
        }
        hadEntities = !entities.entities().isEmpty();
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    /** Non sopravvive al riavvio del mondo: senza gemella sarebbe una porta sul nulla. */
    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
