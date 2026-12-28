package com.legacyheroes.entity;

import com.legacyheroes.block.SuitCaseBlock;
import com.legacyheroes.hero.HeroFlight;
import com.legacyheroes.item.MarkArmorItem;
import com.legacyheroes.item.SuitData;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.network.BeamStyle;
import com.legacyheroes.registry.ModDamageTypes;
import com.legacyheroes.registry.ModEntities;
import com.legacyheroes.registry.ModSounds;
import com.legacyheroes.suit.Hangar;
import com.legacyheroes.suit.SuitAssembly;
import com.legacyheroes.suit.SuitCommands;
import com.legacyheroes.suit.SuitPieces;
import com.legacyheroes.util.Velocity;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Un'armatura vuota guidata dall'IA. Porta con sé i pezzi veri: aspetta, segue, difende, arriva quando è chiamata
 * trovando la strada fra gli ostacoli, si apre per far entrare il pilota e torna da sola nella sua teca.
 */
public class SuitEntity extends PathfinderMob implements OwnableEntity {
    public enum Order { STAY, FOLLOW, DEFEND, COME, HOME }

    private static final EntityDataAccessor<Optional<UUID>> OWNER =
            SynchedEntityData.defineId(SuitEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Integer> ORDER = SynchedEntityData.defineId(SuitEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> OPEN = SynchedEntityData.defineId(SuitEntity.class, EntityDataSerializers.BOOLEAN);
    private static final double SIGHT_RANGE = 24.0;
    private static final int FIRE_INTERVAL = 14;
    private static final float BEAM_DAMAGE = 7.0F;
    private static final EntityDataAccessor<Boolean> DOCKED = SynchedEntityData.defineId(SuitEntity.class, EntityDataSerializers.BOOLEAN);
    private static final int OPENING_TICKS = 13;
    /** Tempo che serve al vetro della teca per salire. */
    private static final int DOOR_TICKS = 11;
    private static final int LAUNCH_TICKS = 9;
    private static final int RELEASE_TICKS = 11;
    /** Oltre questo tempo il viaggio finisce comunque: nessuna armatura resta incastrata. */
    private static final int MAX_TRIP_TICKS = 500;
    private static final int STUCK_TICKS = 50;

    /** Solo sul client: apertura attuale, da 0 a 1. */
    public float openAmount;
    public float openAmountOld;
    private int tripTicks;
    private int stuckTicks;
    private int openTicks;
    private double lastDistance;
    private Vec3 skyExit;
    private Path route;
    private Stage stage = Stage.CRUISE;
    private int stageTicks;
    /** Solo sul client: inclinazione in volo, virata e quanto è dentro la teca. */
    public float tilt;
    public float tiltOld;
    public float bank;
    public float bankOld;
    public float docked;
    public float dockedOld;

    public SuitEntity(EntityType<? extends SuitEntity> type, Level level) {
        super(type, level);
        moveControl = new FlyingMoveControl(this, 25, false);
        setPersistenceRequired();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            setDropChance(slot, 0.0F);
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 100.0)
                .add(Attributes.ARMOR, 14.0)
                .add(Attributes.FLYING_SPEED, 1.0)
                .add(Attributes.MOVEMENT_SPEED, 0.35)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 128.0);
    }

    public static SuitEntity spawn(ServerPlayer owner, Mark mark, Map<EquipmentSlot, ItemStack> pieces, Vec3 position, float yaw, Order order) {
        SuitEntity suit = new SuitEntity(ModEntities.SUIT.get(), owner.level());
        suit.entityData.set(OWNER, Optional.of(owner.getUUID()));
        pieces.forEach((slot, stack) -> suit.setItemSlot(slot, stack.copy()));
        suit.setCustomName(mark.displayName());
        suit.moveTo(position.x, position.y, position.z, yaw, 0.0F);
        suit.setYBodyRot(yaw);
        suit.setYHeadRot(yaw);
        suit.refreshDimensions();
        suit.setOrder(order);
        owner.level().addFreshEntity(suit);
        return suit;
    }

    /** Tutte le armature di quel giocatore nel suo mondo. */
    public static List<SuitEntity> of(ServerPlayer owner) {
        return new ArrayList<>(owner.serverLevel().getEntities(ModEntities.SUIT.get(),
                suit -> owner.getUUID().equals(suit.getOwnerUUID()) && suit.isAlive()));
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(OWNER, Optional.empty());
        entityData.define(ORDER, Order.STAY.ordinal());
        entityData.define(OPEN, false);
        entityData.define(DOCKED, false);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation navigation = new FlyingPathNavigation(this, level);
        navigation.setCanOpenDoors(true);
        navigation.setCanFloat(true);
        navigation.setCanPassDoors(true);
        return navigation;
    }

    // ------------------------------------------------------------ Dati

    public Mark mark() {
        return getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof MarkArmorItem item ? item.getMark() : SuitPieces.wornMark(this);
    }

    public Order order() {
        return Order.values()[entityData.get(ORDER)];
    }

    public void setOrder(Order order) {
        entityData.set(ORDER, order.ordinal());
        tripTicks = 0;
        stuckTicks = 0;
        if (stage != Stage.DOCKED && stage != Stage.RELEASE) {
            enter(onGround() ? Stage.LAUNCH : Stage.CRUISE);
        }
        skyExit = null;
        getNavigation().stop();
        setTarget(null);
    }

    public boolean isOpen() {
        return entityData.get(OPEN);
    }

    public void setOpen(boolean open) {
        entityData.set(OPEN, open);
        openTicks = 0;
        if (!level().isClientSide) {
            playSound(open ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE, 0.9F, 1.2F);
        }
    }

    @Override
    public UUID getOwnerUUID() {
        return entityData.get(OWNER).orElse(null);
    }

    private ServerPlayer onlineOwner() {
        UUID id = getOwnerUUID();
        return id != null && level().getPlayerByUUID(id) instanceof ServerPlayer player ? player : null;
    }

    public Map<EquipmentSlot, ItemStack> pieces() {
        Map<EquipmentSlot, ItemStack> pieces = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : com.legacyheroes.hero.Hero.SUIT_SLOTS) {
            if (!getItemBySlot(slot).isEmpty()) {
                pieces.put(slot, getItemBySlot(slot).copy());
            }
        }
        return pieces;
    }

    @Override
    public EntityDimensions getDimensions(net.minecraft.world.entity.Pose pose) {
        Mark mark = level() == null ? null : mark();
        return super.getDimensions(pose).scale(mark == null ? 1.0F : mark.scale());
    }

    public boolean isAirborne() {
        return !onGround();
    }

    // ------------------------------------------------------------ Comportamento

    /** Le tappe di un viaggio: esce dalla teca, decolla, vola, si posa davanti al pilota e lo avvolge; o il contrario. */
    private enum Stage { DOCKED, GLIDE_OUT, LAUNCH, CRUISE, STATION, WRAP, RELEASE, ALIGN, GLIDE_IN }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            if (tickCount == 4) {
                // Adesso i pezzi sono arrivati dal server: una Hulkbuster occupa molto più spazio
                refreshDimensions();
            }
            openAmountOld = openAmount;
            openAmount = Mth.clamp(openAmount + (isOpen() ? 0.085F : -0.1F), 0.0F, 1.0F);
            animateFlight();
        }
    }

    /** L'inclinazione segue la velocità con dolcezza, invece di scattare a ogni aggiornamento. */
    private void animateFlight() {
        tiltOld = tilt;
        bankOld = bank;
        dockedOld = docked;
        Vec3 moved = position().subtract(xo, yo, zo);
        double forward = moved.dot(Vec3.directionFromRotation(0.0F, yBodyRot));
        float wanted = isAirborne() ? Mth.clamp((float) forward * 1.5F, -0.25F, 1.0F) : 0.0F;
        tilt += (wanted - tilt) * 0.22F;
        float turn = Mth.clamp(Mth.wrapDegrees(yBodyRot - yBodyRotO) * 3.0F, -40.0F, 40.0F);
        bank += ((isAirborne() ? turn : 0.0F) * Math.max(0.0F, tilt) - bank) * 0.2F;
        docked += ((entityData.get(DOCKED) ? 1.0F : 0.0F) - docked) * 0.25F;
    }

    /** true se i propulsori sono accesi, anche mentre galleggia ferma a mezz'aria. */
    public boolean isHovering() {
        return isAirborne() && !entityData.get(DOCKED);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        ServerPlayer owner = onlineOwner();
        stageTicks++;
        if (stage == Stage.RELEASE) {
            release(owner);
            return;
        }
        if (isOpen() && ++openTicks > OPENING_TICKS && order() != Order.COME) {
            setOpen(false);
        }
        if (owner == null || owner.level() != level()) {
            if (order() == Order.COME || order() == Order.HOME) {
                storeAndLeave();
            } else {
                rest();
            }
            return;
        }
        switch (order()) {
            case STAY -> rest();
            case FOLLOW -> follow(owner);
            case DEFEND -> defend(owner);
            case COME -> come(owner);
            case HOME -> goHome(owner);
        }
    }

    private void enter(Stage next) {
        stage = next;
        stageTicks = 0;
        entityData.set(DOCKED, next == Stage.DOCKED || next == Stage.GLIDE_IN);
    }

    /** Parte dall'interno della teca: prima deve aprirsi il vetro. */
    public void startInCase() {
        enter(Stage.DOCKED);
    }

    /** Il pilota è appena uscito: l'armatura si apre alle sue spalle e lo lascia andare. */
    public void startRelease(ServerPlayer pilot) {
        enter(Stage.RELEASE);
        setOpen(true);
        setNoGravity(true);
    }

    private void release(ServerPlayer pilot) {
        setDeltaMovement(Vec3.ZERO);
        if (stageTicks == RELEASE_TICKS && pilot != null) {
            Vec3 back = Vec3.directionFromRotation(0.0F, yBodyRot + 180.0F);
            pilot.setDeltaMovement(back.x * 0.55, 0.12, back.z * 0.55);
            pilot.hurtMarked = true;
        }
        if (stageTicks > RELEASE_TICKS + 8) {
            openTicks = OPENING_TICKS - 4;
            setNoGravity(order() == Order.HOME);
            enter(onGround() || order() != Order.HOME ? Stage.LAUNCH : Stage.CRUISE);
        }
    }

    /** In piedi, ferma e vigile. */
    private void rest() {
        noPhysics = false;
        setNoGravity(false);
        setDeltaMovement(getDeltaMovement().multiply(0.4, 1.0, 0.4));
    }

    private void follow(ServerPlayer owner) {
        double distance = distanceTo(owner);
        if (distance > 4.5) {
            setNoGravity(true);
            fly(owner.position().add(0.0, HeroFlight.isFlying(owner) ? 0.0 : 0.3, 0.0), distance > 16.0 ? 2.2 : 1.3, false);
            if (distance > 60.0) {
                moveTo(owner.getX(), owner.getY() + 12.0, owner.getZ());
            }
        } else {
            getNavigation().stop();
            rest();
        }
        if (distance < 8.0) {
            lookAt(owner, 20.0F, 20.0F);
        }
    }

    private void defend(ServerPlayer owner) {
        LivingEntity enemy = findEnemy(owner);
        setTarget(enemy);
        if (enemy == null) {
            follow(owner);
            return;
        }
        setNoGravity(true);
        double angle = tickCount * 0.03 + getId();
        fly(enemy.position().add(Math.cos(angle) * 6.0, 2.5, Math.sin(angle) * 6.0), 1.5, false);
        lookAt(enemy, 40.0F, 40.0F);
        if (tickCount % FIRE_INTERVAL == 0 && hasLineOfSight(enemy) && SuitData.consumeEnergy(getItemBySlot(EquipmentSlot.CHEST), 3_000)) {
            Mark mark = mark();
            enemy.hurt(ModDamageTypes.source(level(), ModDamageTypes.ENERGY_BEAM, this, owner), BEAM_DAMAGE * (mark == null ? 1.0F : mark.power()));
            BeamStyle.REPULSOR.send((ServerLevel) level(), getEyePosition().add(0.0, -0.35, 0.0), enemy.getBoundingBox().getCenter());
            playSound(ModSounds.REPULSOR.get(), 0.7F, 1.2F);
        }
    }

    private LivingEntity findEnemy(ServerPlayer owner) {
        for (LivingEntity candidate : new LivingEntity[]{owner.getLastHurtMob(), owner.getLastHurtByMob()}) {
            if (isValidEnemy(owner, candidate)) {
                return candidate;
            }
        }
        if (tickCount % 5 != 0 && isValidEnemy(owner, getTarget())) {
            return getTarget();
        }
        return level().getEntitiesOfClass(Mob.class, owner.getBoundingBox().inflate(SIGHT_RANGE),
                        mob -> mob instanceof Enemy && isValidEnemy(owner, mob) && hasLineOfSight(mob))
                .stream().min(Comparator.comparingDouble(owner::distanceToSqr)).orElse(null);
    }

    private boolean isValidEnemy(ServerPlayer owner, LivingEntity entity) {
        boolean friendly = entity == owner || entity instanceof OwnableEntity pet && owner.getUUID().equals(pet.getOwnerUUID());
        boolean allowedPlayer = !(entity instanceof Player player) || owner.canHarmPlayer(player) && !player.isCreative();
        return entity != null && entity.isAlive() && !friendly && allowedPlayer
                && entity.level() == level() && entity.distanceTo(owner) <= SIGHT_RANGE * 1.5;
    }

    // ------------------------------------------------------------ Volo

    /**
     * Vola verso la meta aggirando gli ostacoli; se è bloccata a lungo attraversa quello che ha davanti.
     *
     * @param arching da lontano prende quota e scende solo alla fine, invece di sfiorare il terreno
     */
    private void fly(Vec3 destination, double speed, boolean arching) {
        double distance = position().distanceTo(destination);
        double horizontal = destination.subtract(position()).horizontalDistance();
        stuckTicks = distance > lastDistance - 0.02 ? stuckTicks + 1 : Math.max(0, stuckTicks - 2);
        lastDistance = distance;
        noPhysics = stuckTicks > STUCK_TICKS;
        Vec3 heading = arching && horizontal > 5.0 ? destination.add(0.0, Math.min(6.0, horizontal * 0.4), 0.0) : destination;
        if (!noPhysics && !isWayClear(heading)) {
            if (route == null || tickCount % 12 == 0) {
                route = getNavigation().createPath(BlockPos.containing(destination), 1);
            }
            heading = nextWaypoint(destination);
            speed *= 0.7;
        } else {
            route = null;
        }
        Vec3 direction = heading.subtract(position());
        double push = Math.min(0.22 * speed, distance < 3.0 ? direction.length() * 0.09 : 0.22 * speed);
        setDeltaMovement(getDeltaMovement().scale(0.8).add(direction.normalize().scale(push)));
        if (getDeltaMovement().horizontalDistanceSqr() > 0.01) {
            float yaw = (float) Math.toDegrees(Math.atan2(-getDeltaMovement().x, getDeltaMovement().z));
            face(yaw, 0.3F);
        }
    }

    private void face(float yaw, float amount) {
        setYRot(Mth.rotLerp(amount, getYRot(), yaw));
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
    }

    /** Il punto più lontano del percorso che si può raggiungere in linea retta: così gli angoli si tagliano invece di seguirli a scatti. */
    private Vec3 nextWaypoint(Vec3 destination) {
        if (route != null) {
            for (int i = route.getNodeCount() - 1; i >= 0; i--) {
                Vec3 point = Vec3.atBottomCenterOf(route.getNodePos(i)).add(0.0, 0.1, 0.0);
                if (point.distanceTo(position()) < 0.6 && i < route.getNodeCount() - 1) {
                    return Vec3.atBottomCenterOf(route.getNodePos(i + 1)).add(0.0, 0.1, 0.0);
                }
                if (isWayClear(point)) {
                    return point;
                }
            }
        }
        // Senza un percorso si prende quota, e da lì si guarda meglio
        return position().add(destination.subtract(position()).multiply(0.1, 0.0, 0.1)).add(0.0, 3.0, 0.0);
    }

    /** true se tutto il corpo passa in linea retta, non solo lo sguardo. */
    private boolean isWayClear(Vec3 destination) {
        Vec3 side = destination.subtract(position()).cross(new Vec3(0.0, 1.0, 0.0)).normalize().scale(getBbWidth() * 0.55);
        for (double height : new double[]{0.15, getBbHeight() * 0.95}) {
            for (int sign = -1; sign <= 1; sign += 2) {
                Vec3 offset = side.scale(sign).add(0.0, height, 0.0);
                if (level().clip(new ClipContext(position().add(offset), destination.add(offset), ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Decollo in verticale: i propulsori si accendono, le gambe si staccano da terra e poi si parte. */
    private void launch() {
        setNoGravity(true);
        noPhysics = false;
        setDeltaMovement(0.0, Math.min(0.42, 0.05 * stageTicks), 0.0);
        if (stageTicks == 1) {
            playSound(ModSounds.THRUSTER.get(), 0.7F, 1.3F);
        }
        if (stageTicks >= LAUNCH_TICKS) {
            enter(Stage.CRUISE);
        }
    }

    // ------------------------------------------------------------ Dalla teca al pilota

    private SuitCaseBlock caseAt(BlockPos pos) {
        return level().getBlockState(pos).getBlock() instanceof SuitCaseBlock block ? block : null;
    }

    /** Esce dalla teca, vola dal pilota, gli si posa davanti di spalle, si apre e lo avvolge. */
    private void come(ServerPlayer owner) {
        setNoGravity(true);
        boolean falling = Velocity.ticksToImpact(owner) < 60.0;
        if (++tripTicks > MAX_TRIP_TICKS && stage != Stage.WRAP) {
            moveTo(owner.getX(), owner.getY(), owner.getZ(), owner.yBodyRot, 0.0F);
            enter(Stage.WRAP);
            setOpen(true);
        }
        Vec3 velocity = Velocity.of(owner);
        Vec3 forward = Vec3.directionFromRotation(0.0F, owner.yBodyRot);
        Vec3 station = owner.position().add(forward.scale(0.55 + getBbWidth() * 0.7));
        switch (stage) {
            case DOCKED -> {
                // Il vetro si apre prima che si muova
                noPhysics = true;
                setDeltaMovement(Vec3.ZERO);
                if (stageTicks >= DOOR_TICKS) {
                    enter(Stage.GLIDE_OUT);
                }
            }
            case GLIDE_OUT -> {
                noPhysics = true;
                Vec3 out = Vec3.directionFromRotation(0.0F, getYRot());
                setDeltaMovement(out.x * 0.17, stageTicks < 6 ? 0.02 : 0.05, out.z * 0.17);
                if (stageTicks >= 10) {
                    enter(Stage.LAUNCH);
                }
            }
            case LAUNCH, RELEASE -> launch();
            case CRUISE, ALIGN, GLIDE_IN -> {
                Vec3 ahead = station.add(velocity.scale(falling ? 5.0 : 2.0));
                double distance = position().distanceTo(station);
                if (distance < (falling ? 4.0 : 1.7)) {
                    enter(Stage.STATION);
                    getNavigation().stop();
                } else {
                    fly(ahead, falling ? 5.5 : distance > 12.0 ? 2.8 : 1.7, !falling);
                    if (falling) {
                        // Segue chi precipita alla sua stessa velocità
                        setDeltaMovement(getDeltaMovement().add(0.0, velocity.y * 0.35, 0.0));
                    }
                }
            }
            case STATION -> {
                noPhysics = true;
                Vec3 offset = station.subtract(position());
                setDeltaMovement(offset.scale(falling ? 0.7 : 0.3).add(velocity));
                face(owner.yBodyRot, falling ? 0.7F : 0.35F);
                if (offset.length() > 6.0) {
                    enter(Stage.CRUISE);
                    return;
                }
                boolean aligned = offset.length() < 0.35 && Math.abs(Mth.wrapDegrees(getYRot() - owner.yBodyRot)) < 25.0F;
                if (!isOpen() && (aligned || falling || stageTicks > 16)) {
                    openTicks = 0;
                    setOpen(true);
                } else if (isOpen() && ++openTicks >= (falling ? 4 : OPENING_TICKS)) {
                    enter(Stage.WRAP);
                }
            }
            case WRAP -> {
                noPhysics = true;
                Vec3 offset = owner.position().subtract(position());
                setDeltaMovement(offset.scale(falling ? 0.8 : 0.34).add(velocity));
                face(owner.yBodyRot, 0.6F);
                if (offset.length() < 0.2 || stageTicks > 12) {
                    enter(owner);
                }
            }
        }
    }

    /** Il pilota è dentro: i pezzi passano dall'entità al giocatore e si richiudono su di lui. */
    public void enter(ServerPlayer owner) {
        Mark mark = mark();
        if (mark == null || SuitAssembly.isRunning(owner) || SuitPieces.wornMark(owner) != null || !isAlive()) {
            return;
        }
        Map<EquipmentSlot, ItemStack> pieces = pieces();
        discard();
        Hangar.of(owner).setSelected(mark.number());
        SuitAssembly.start(owner, mark, Mark.Assembly.AUTOPILOT, pieces, null, null);
    }

    private void goHome(ServerPlayer owner) {
        setNoGravity(true);
        Mark mark = mark();
        GlobalPos home = mark == null ? null : Hangar.of(owner).home(mark.number());
        boolean reachable = home != null && home.dimension() == level().dimension() && level().isLoaded(home.pos())
                && caseAt(home.pos()) != null && home.pos().getCenter().distanceTo(position()) < 160.0;
        if (stage == Stage.LAUNCH || stage == Stage.DOCKED || stage == Stage.STATION || stage == Stage.WRAP) {
            launch();
            return;
        }
        if (!reachable) {
            if (skyExit == null) {
                skyExit = position().add(random.nextGaussian() * 12.0, 48.0, random.nextGaussian() * 12.0);
            }
            fly(skyExit, 2.2, false);
            if (++tripTicks > 60) {
                storeAndLeave();
            }
            return;
        }
        float facing = level().getBlockState(home.pos()).getValue(SuitCaseBlock.FACING).toYRot();
        Vec3 inside = Vec3.atBottomCenterOf(home.pos()).add(0.0, SuitCaseBlock.FLOOR, 0.0);
        Vec3 door = inside.add(Vec3.directionFromRotation(0.0F, facing).scale(1.7)).add(0.0, 0.25, 0.0);
        tripTicks++;
        switch (stage) {
            case ALIGN -> {
                // Davanti al vetro si gira di spalle mentre la teca si apre
                noPhysics = true;
                setDeltaMovement(door.subtract(position()).scale(0.25));
                face(facing, 0.25F);
                if (stageTicks == 6) {
                    SuitCommands.openCase(level(), home.pos());
                }
                if (stageTicks > 6 + DOOR_TICKS) {
                    enter(Stage.GLIDE_IN);
                }
            }
            case GLIDE_IN -> {
                noPhysics = true;
                setDeltaMovement(inside.subtract(position()).scale(0.2));
                face(facing, 0.5F);
                if (inside.distanceTo(position()) < 0.12 || stageTicks > 24) {
                    storeAndLeave();
                }
            }
            default -> {
                double distance = position().distanceTo(door);
                if (distance < 1.2 || tripTicks > MAX_TRIP_TICKS) {
                    enter(Stage.ALIGN);
                } else {
                    fly(door, distance > 12.0 ? 2.6 : 1.5, true);
                }
            }
        }
    }

    /** Rimette i pezzi nella sala del proprietario, anche se non è in gioco. */
    public void storeAndLeave() {
        Mark mark = mark();
        UUID owner = getOwnerUUID();
        if (mark != null && owner != null && level() instanceof ServerLevel level) {
            Hangar.get(level.getServer()).bay(owner).store(mark, pieces(), level.getGameTime());
        }
        discard();
    }

    /** Non spinge e non si fa spingere: altrimenti sposterebbe il pilota mentre lo avvolge. */
    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {
    }

    // ------------------------------------------------------------ Interazione e danni

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!player.getUUID().equals(getOwnerUUID())) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer && hand == InteractionHand.MAIN_HAND) {
            SuitCommands.openOrders(serverPlayer, this);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public void die(DamageSource source) {
        ServerPlayer owner = onlineOwner();
        if (owner != null) {
            owner.displayClientMessage(Component.translatable("message.legacyheroes.suit_disabled", getDisplayName()), false);
        }
        if (!level().isClientSide) {
            ((ServerLevel) level()).sendParticles(ParticleTypes.EXPLOSION, getX(), getY(0.5), getZ(), 3, 0.4, 0.5, 0.4, 0.0);
            storeAndLeave();
        }
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        boolean byOwner = source.getEntity() != null && source.getEntity().getUUID().equals(getOwnerUUID());
        return super.isInvulnerableTo(source) || byOwner || source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypes.IN_WALL);
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean canBeLeashed(Player player) {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ANVIL_HIT;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (getOwnerUUID() != null) {
            tag.putUUID("Owner", getOwnerUUID());
        }
        tag.putString("Order", order().name());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Owner")) {
            entityData.set(OWNER, Optional.of(tag.getUUID("Owner")));
        }
        if (tag.contains("Order")) {
            entityData.set(ORDER, Order.valueOf(tag.getString("Order")).ordinal());
        }
        refreshDimensions();
    }
}
