package com.legacyheroes.hero;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.network.BeamPacket;
import com.legacyheroes.network.BeamStyle;
import com.legacyheroes.network.EffectKind;
import com.legacyheroes.network.EffectPacket;
import com.legacyheroes.network.HeroAnimationPacket;
import com.legacyheroes.network.ModNetwork;
import com.legacyheroes.registry.ModItems;
import com.mojang.math.Transformation;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * La forgia della stella morente. Thor apre le paratie e regge la luce mentre il fabbro cola il metallo;
 * tutto ciò che accade si vede solo da dentro l'officina, perché gli effetti partono solo in quel mondo.
 */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID)
public final class ForgeScene {
    public static final String SMITH_TAG = "legacyheroes_eitri";
    public static final BlockPos HALL = new BlockPos(0, 64, 0);
    public static final int URU_COST = 9;
    public static final int LENGTH = 250;
    private static final int OPEN_FROM = 30;
    private static final int OPEN_UNTIL = 60;
    private static final int CLOSE_FROM = 165;
    private static final int RISE_FROM = 200;
    private static final Map<UUID, Scene> ACTIVE = new HashMap<>();

    private static final class Scene {
        private final ServerLevel level;
        private final BlockPos hall;
        private int age;
        private Display.ItemDisplay weapon;
        private final Set<UUID> viewers = new HashSet<>();

        private Scene(ServerLevel level, BlockPos hall) {
            this.level = level;
            this.hall = hall;
        }
    }

    private ForgeScene() {
    }

    // ------------------------------------------------------------ Dove stanno le cose, rispetto al centro della sala

    static Vec3 star(BlockPos hall) {
        return Vec3.atCenterOf(hall.offset(0, 4, -15));
    }

    static Vec3 anchor(BlockPos hall) {
        return Vec3.atBottomCenterOf(hall.offset(0, 1, -8));
    }

    static Vec3 mould(BlockPos hall) {
        return Vec3.atCenterOf(hall.offset(0, 1, -3));
    }

    static Iterable<BlockPos> shutters(BlockPos hall) {
        return BlockPos.betweenClosed(hall.offset(-2, 1, -10), hall.offset(2, 6, -10));
    }

    public static void buildHall(ServerLevel level, BlockPos hall) {
        for (BlockPos pos : BlockPos.betweenClosed(hall.offset(-12, -2, -22), hall.offset(12, 12, 12))) {
            int dx = Math.abs(pos.getX() - hall.getX());
            int y = pos.getY() - hall.getY();
            int dz = pos.getZ() - hall.getZ();
            BlockState state = Blocks.AIR.defaultBlockState();
            if (y == 0 || y == -1) {
                state = (dx + dz) % 4 == 0 ? Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState() : Blocks.POLISHED_DEEPSLATE.defaultBlockState();
            } else if ((dx == 12 || dz == 12) && y < 9) {
                state = y % 4 == 3 ? Blocks.CUT_COPPER.defaultBlockState() : Blocks.DEEPSLATE_TILES.defaultBlockState();
            } else if (dz == -10 && dx > 2 && y < 9) {
                state = Blocks.IRON_BLOCK.defaultBlockState();
            }
            SpaceTravel.set(level, pos, state);
        }
        // La stella, oltre le paratie
        for (BlockPos pos : BlockPos.betweenClosed(hall.offset(-4, 0, -19), hall.offset(4, 8, -11))) {
            if (pos.distSqr(hall.offset(0, 4, -15)) <= 16) {
                SpaceTravel.set(level, pos, pos.distSqr(hall.offset(0, 4, -15)) <= 4 ? Blocks.GLOWSTONE.defaultBlockState() : Blocks.SHROOMLIGHT.defaultBlockState());
            }
        }
        closeShutters(level, hall);
        SpaceTravel.set(level, hall.offset(0, 0, -3), Blocks.MAGMA_BLOCK.defaultBlockState());
        SpaceTravel.set(level, hall.offset(0, 1, -3), Blocks.ANVIL.defaultBlockState());
        for (int side = -1; side <= 1; side += 2) {
            SpaceTravel.set(level, hall.offset(side * 3, 1, -3), Blocks.BLAST_FURNACE.defaultBlockState());
            SpaceTravel.set(level, hall.offset(side * 6, 1, 4), Blocks.LANTERN.defaultBlockState());
        }
        SpaceTravel.smith(level, Vec3.atBottomCenterOf(hall.offset(3, 1, -1)));
    }

    private static void closeShutters(ServerLevel level, BlockPos hall) {
        shutters(hall).forEach(pos -> SpaceTravel.set(level, pos.immutable(), Blocks.IRON_BARS.defaultBlockState()));
    }

    // ------------------------------------------------------------ Il fabbro

    @SubscribeEvent
    public static void onSmith(PlayerInteractEvent.EntityInteract event) {
        if (event.getTarget() instanceof Villager smith && smith.getTags().contains(SMITH_TAG) && event.getHand() == InteractionHand.MAIN_HAND) {
            if (event.getEntity() instanceof ServerPlayer player) {
                ask(player, HALL);
            }
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
            event.setCanceled(true);
        }
    }

    private static boolean inside(ServerPlayer viewer) {
        return viewer.level().dimension() == SpaceTravel.FORGE && Math.abs(viewer.getX() - 0.5) < 12.0
                && viewer.getZ() >= -9.0 && viewer.getZ() < 12.0 && viewer.getY() >= 65.0 && viewer.getY() < 77.0;
    }

    private static void broadcast(ServerLevel level, Object packet) {
        for (ServerPlayer viewer : level.players()) {
            if (inside(viewer)) {
                ModNetwork.sendTo(viewer, packet);
            }
        }
    }

    private static void sound(ServerLevel level, SoundEvent sound, float volume, float pitch) {
        for (ServerPlayer viewer : level.players()) {
            if (inside(viewer)) {
                viewer.playNotifySound(sound, SoundSource.BLOCKS, volume, pitch);
            }
        }
    }

    private static void particles(ServerLevel level, ParticleOptions type, double x, double y, double z,
                                  int count, double dx, double dy, double dz, double speed) {
        for (ServerPlayer viewer : level.players()) {
            if (inside(viewer)) {
                level.sendParticles(viewer, type, false, x, y, z, count, dx, dy, dz, speed);
            }
        }
    }

    // Solo un modello per gli osservatori in sala: non entra nel mondo né negli inventari.
    private static Display.ItemDisplay preview(ServerLevel level) {
        Display.ItemDisplay model = new Display.ItemDisplay(EntityType.ITEM_DISPLAY, level);
        CompoundTag data = model.saveWithoutId(new CompoundTag());
        data.put("item", new ItemStack(ModItems.STORMBREAKER.get()).save(new CompoundTag()));
        data.putString("item_display", "fixed");
        Transformation pose = new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(1.55F), new Quaternionf());
        data.put("transformation", Transformation.EXTENDED_CODEC.encodeStart(NbtOps.INSTANCE, pose).result().orElseThrow());
        CompoundTag light = new CompoundTag();
        light.putInt("sky", 15);
        light.putInt("block", 15);
        data.put("brightness", light);
        model.load(data);
        return model;
    }

    private static void showWeapon(Scene scene, boolean visible) {
        if (scene.weapon == null) {
            return;
        }
        int id = scene.weapon.getId();
        for (ServerPlayer viewer : scene.level.players()) {
            if (visible && inside(viewer)) {
                if (scene.viewers.add(viewer.getUUID())) {
                    viewer.connection.send(scene.weapon.getAddEntityPacket());
                    var metadata = scene.weapon.getEntityData().getNonDefaultValues();
                    if (metadata != null) {
                        viewer.connection.send(new ClientboundSetEntityDataPacket(id, metadata));
                    }
                } else {
                    viewer.connection.send(new ClientboundTeleportEntityPacket(scene.weapon));
                }
            } else if (scene.viewers.remove(viewer.getUUID())) {
                viewer.connection.send(new ClientboundRemoveEntitiesPacket(id));
            }
        }
    }

    private static void say(ServerPlayer player, String line) {
        player.sendSystemMessage(Component.translatable("eitri.legacyheroes." + line));
    }

    /** Il fabbro forgia solo per Thor, con l'uru, e una lama alla volta. */
    public static boolean ask(ServerPlayer player, BlockPos hall) {
        if (!HALL.equals(hall) || !inside(player) || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        if (!Heroes.THOR.isWornBy(player)) {
            say(player, "only_thor");
            return false;
        }
        if (!ACTIVE.isEmpty()) {
            say(player, "busy");
            return false;
        }
        if (player.getInventory().countItem(ModItems.URU_INGOT.get()) < URU_COST) {
            say(player, "needs_uru");
            return false;
        }
        int left = URU_COST;
        for (int i = 0; i < player.getInventory().getContainerSize() && left > 0; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(ModItems.URU_INGOT.get())) {
                int taken = Math.min(left, stack.getCount());
                stack.shrink(taken);
                left -= taken;
            }
        }
        ACTIVE.put(player.getUUID(), new Scene(player.serverLevel(), hall.immutable()));
        say(player, "begin");
        return true;
    }

    public static boolean isRunning(ServerPlayer player) {
        return ACTIVE.containsKey(player.getUUID());
    }

    // ------------------------------------------------------------ La scena, un tick alla volta

    public static void tick(ServerPlayer player) {
        Scene scene = ACTIVE.get(player.getUUID());
        if (scene == null) {
            return;
        }
        ServerLevel level = player.serverLevel();
        if (scene.level != level || !inside(player) || player.isSpectator() || !player.isAlive() || !Heroes.THOR.isWornBy(player) || scene.age > 0 && player.position().distanceToSqr(anchor(scene.hall)) > 144.0) {
            abort(player, scene);
            return;
        }
        int age = ++scene.age;
        Vec3 anchor = anchor(scene.hall);
        Vec3 star = star(scene.hall);
        Vec3 mould = mould(scene.hall);
        // Thor regge le paratie: resta al suo posto, rivolto alla stella
        if (age == 1 || player.position().distanceToSqr(anchor) > 0.04) {
            player.teleportTo(level, anchor.x, anchor.y, anchor.z, 180.0F, -10.0F);
        }
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        if (age == 1 || age == OPEN_FROM - 5 || age % 70 == 0 && age < RISE_FROM) {
            broadcast(level, new HeroAnimationPacket(player.getId(), "overcharge"));
        }
        if (age == 10) {
            say(player, "open");
        }
        if (age >= OPEN_FROM && age <= OPEN_UNTIL && age % 5 == 0) {
            // Le sbarre si aprono dal centro verso i lati
            int step = (age - OPEN_FROM) / 5;
            for (BlockPos pos : shutters(scene.hall)) {
                if (Math.abs(pos.getX() - scene.hall.getX()) <= step) {
                    SpaceTravel.set(level, pos.immutable(), Blocks.AIR.defaultBlockState());
                }
            }
            sound(level, SoundEvents.IRON_DOOR_OPEN, 1.4F, 0.5F);
        }
        if (age > OPEN_UNTIL && age < CLOSE_FROM) {
            if (age % 3 == 0) {
                broadcast(level, new BeamPacket(BeamStyle.GOLD_BOLT, star, anchor.add(0.0, 1.2, 0.0)));
                broadcast(level, new BeamPacket(BeamStyle.SKY_BOLT, anchor.add(0.0, 1.2, 0.0), mould));
            }
            if (age % 4 == 0) {
                particles(level, ParticleTypes.LAVA, mould.x, mould.y + 0.4, mould.z, 3, 0.2, 0.1, 0.2, 0.0);
                particles(level, ParticleTypes.FLAME, mould.x, mould.y + 0.6, mould.z, 10, 0.3, 0.2, 0.3, 0.02);
                particles(level, ParticleTypes.ELECTRIC_SPARK, anchor.x, anchor.y + 1.2, anchor.z, 12, 0.4, 0.6, 0.4, 0.3);
            }
            if (age % 20 == 0) {
                sound(level, SoundEvents.ANVIL_USE, 1.0F, 0.7F);
                // La luce brucia, ma il dio non cade
                if (player.getHealth() > 6.0F) {
                    player.hurt(player.damageSources().inFire(), 1.0F);
                }
            }
            if (age == 100) {
                say(player, "hold");
            }
        }
        if (age == CLOSE_FROM) {
            closeShutters(level, scene.hall);
            sound(level, SoundEvents.IRON_DOOR_CLOSE, 1.4F, 0.5F);
            say(player, "cooling");
        }
        if (age == RISE_FROM) {
            broadcast(level, new HeroAnimationPacket(player.getId(), "storm"));
            scene.weapon = preview(level);
        }
        if (scene.weapon != null && age < LENGTH) {
            double lift = Math.min(1.0, (age - RISE_FROM) / 20.0);
            double flight = Math.max(0.0, (age - RISE_FROM - 20) / 30.0);
            double t = flight * flight * (3.0 - 2.0 * flight);
            Vec3 start = mould.add(0.0, 1.0 + lift * 0.65, 0.0);
            Vec3 hand = anchor.add(player.getMainHandItem().isEmpty() ? 0.45 : -0.45, 1.25, -0.5);
            Vec3 next = start.lerp(hand, t).add(0.0, 0.35 * Math.sin(Math.PI * t), 0.0);
            scene.weapon.moveTo(next.x, next.y, next.z, 70.0F + 360.0F * (float) lift + 160.0F * (float) t, 0.0F);
            showWeapon(scene, true);
            if (age % 2 == 0) {
                broadcast(level, new BeamPacket(BeamStyle.GOLD_SPARK, next, next.add(level.random.nextGaussian(), level.random.nextGaussian(), level.random.nextGaussian())));
                particles(level, ParticleTypes.ELECTRIC_SPARK, next.x, next.y, next.z, 6, 0.3, 0.3, 0.3, 0.2);
            }
        }
        if (age >= LENGTH) {
            finish(player, scene, level);
        }
    }

    private static void finish(ServerPlayer player, Scene scene, ServerLevel level) {
        ACTIVE.remove(player.getUUID());
        showWeapon(scene, false);
        ItemStack blade = new ItemStack(ModItems.STORMBREAKER.get());
        if (player.getMainHandItem().isEmpty()) {
            player.setItemInHand(InteractionHand.MAIN_HAND, blade);
        } else if (player.getOffhandItem().isEmpty()) {
            player.setItemInHand(InteractionHand.OFF_HAND, blade);
        } else if (!player.getInventory().add(blade)) {
            player.drop(blade, false);
        }
        sound(level, SoundEvents.TRIDENT_THUNDER, 0.75F, 1.25F);
        broadcast(level, new BeamPacket(BeamStyle.GOLD_BOLT, player.position().add(0.0, 8.0, 0.0), player.getEyePosition()));
        broadcast(level, new EffectPacket(EffectKind.SHOCK_RINGS, 0, player.position().add(0.0, 1.0, 0.0),
                new Vec3(0.0, 1.0, 0.0), 4.0F, 18, 0xFFC63A));
        say(player, "done");
    }

    private static void abort(ServerPlayer player, Scene scene) {
        ACTIVE.remove(player.getUUID());
        showWeapon(scene, false);
        if (scene.level.isLoaded(scene.hall)) {
            closeShutters(scene.level, scene.hall);
        }
        // L'uru non va perso: la lama si riprende da capo
        ItemStack refund = new ItemStack(ModItems.URU_INGOT.get(), URU_COST);
        if (!player.getInventory().add(refund)) {
            player.drop(refund, false);
        }
        say(player, "interrupted");
    }

    static void forget(ServerPlayer player) {
        Scene scene = ACTIVE.get(player.getUUID());
        if (scene != null) {
            abort(player, scene);
        }
    }
}