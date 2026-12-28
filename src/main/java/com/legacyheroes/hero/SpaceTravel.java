package com.legacyheroes.hero;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.registry.ModBlocks;
import com.legacyheroes.registry.ModItems;
import com.legacyheroes.suit.SuitParts;
import com.legacyheroes.util.Velocity;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;

/**
 * Lo spazio: si sale oltre le nuvole volando (Iron Man e Thor) o si entra con un portale di Strange.
 * L'orbita ospita i pianeti visibili; toccandoli si scende sulla loro superficie, ognuno con la sua gravità.
 */
public final class SpaceTravel {
    public static final ResourceKey<Level> ORBIT = key("orbita");
    public static final ResourceKey<Level> VETRIA = key("vetria");
    public static final ResourceKey<Level> FERRALTO = key("ferralto");
    public static final ResourceKey<Level> FORGE = key("officina");
    /** Quota oltre la quale si lascia l'atmosfera. */
    public static final int EXIT_HEIGHT = 360;
    private static final int HEAT_HEIGHT = 300;
    private static final UUID GRAVITY_ID = UUID.fromString("6e0f6d31-5e4a-4c2c-9b8e-8a1fd2c6a907");
    private static final String COOLDOWN = "legacyheroes_space_trip";

    /** Un corpo celeste visto dall'orbita: dove sta, quanto è grande e dove si arriva toccandolo. */
    public record Body(ResourceKey<Level> world, BlockPos center, int radius, double gravity, String name) {
    }

    public static final Map<ResourceKey<Level>, Body> BODIES = Map.of(
            VETRIA, new Body(VETRIA, new BlockPos(84, 132, 10), 20, 0.45, "vetria"),
            FERRALTO, new Body(FERRALTO, new BlockPos(-80, 122, 36), 16, 1.6, "ferralto"),
            FORGE, new Body(FORGE, new BlockPos(6, 140, -92), 11, 1.0, "officina"));

    /** Per mondo e non per nome: in singolo si passa da una partita all'altra senza riavviare il gioco. */
    private static final Set<Level> READY = Collections.newSetFromMap(new WeakHashMap<>());
    private static final String DEPARTURE = "legacyheroes_space_departure";

    public static final java.util.List<ResourceKey<Level>> WORLDS = java.util.List.of(ORBIT, VETRIA, FERRALTO, FORGE);

    private SpaceTravel() {
    }

    private static ResourceKey<Level> key(String name) {
        return ResourceKey.create(Registries.DIMENSION, LegacyHeroes.id(name));
    }

    public static boolean isSpace(Level level) {
        ResourceKey<Level> dimension = level.dimension();
        return dimension == ORBIT || BODIES.containsKey(dimension);
    }

    public static double gravity(Level level) {
        Body body = BODIES.get(level.dimension());
        return level.dimension() == ORBIT ? 0.12 : body == null ? 1.0 : body.gravity();
    }

    /** Solo chi vola con le proprie forze può bucare l'atmosfera. */
    public static boolean canLeaveAtmosphere(ServerPlayer player, Hero hero) {
        return hero == Heroes.THOR || hero == Heroes.IRON_MAN && hero.canFly(player) && SuitParts.of(player).size() == 8;
    }

    /** Si respira solo dentro un'armatura chiusa, con la pelle di un dio o con la magia. */
    public static boolean canBreathe(ServerPlayer player, Hero hero) {
        return player.isCreative() || player.isSpectator() || hero == Heroes.THOR || hero == Heroes.DOCTOR_STRANGE
                || hero == Heroes.IRON_MAN && SuitParts.has(player, com.legacyheroes.suit.BodyPart.HELMET);
    }

    // ------------------------------------------------------------ Ogni tick

    static void tick(ServerPlayer player, Hero hero) {
        ServerLevel level = player.serverLevel();
        applyGravity(player, level);
        if (level.dimension() == Level.OVERWORLD) {
            if (player.getY() > HEAT_HEIGHT && Velocity.of(player).y > 0.01 && canLeaveAtmosphere(player, hero)) {
                // L'attrito dell'aria accende l'armatura
                level.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 1.0, player.getZ(), 6, 0.4, 0.6, 0.4, 0.02);
                if (player.getY() > EXIT_HEIGHT && ready(player)) {
                    ServerLevel orbit = player.server.getLevel(ORBIT);
                    if (orbit != null) {
                        // Al ritorno si ricade dove si era partiti
                        player.getPersistentData().putLong(DEPARTURE, player.blockPosition().asLong());
                        travel(player, orbit, new Vec3(player.getRandom().nextInt(5) - 1.5, 120.0, player.getRandom().nextInt(5) - 1.5));
                        player.sendSystemMessage(Component.translatable("message.legacyheroes.orbit"));
                    }
                }
            }
            return;
        }
        if (!isSpace(level)) {
            return;
        }
        prepare(level);
        if (player.tickCount % 20 == 0 && !canBreathe(player, hero)) {
            player.hurt(player.damageSources().drown(), 2.0F);
            player.displayClientMessage(Component.translatable("message.legacyheroes.no_air"), true);
        }
        if (level.dimension() == ORBIT) {
            orbitTick(player, level, hero);
        } else if (player.getY() > 200.0 && canLeaveAtmosphere(player, hero) && ready(player)) {
            Body body = BODIES.get(level.dimension());
            ServerLevel orbit = player.server.getLevel(ORBIT);
            if (orbit != null) {
                Vec3 out = Vec3.atCenterOf(body.center()).add(0.0, body.radius() + 6.0, 0.0);
                travel(player, orbit, out);
            }
        } else if (player.getY() < 10.0) {
            // Chi cade dal bordo del pianeta torna alla piazzola di arrivo
            player.teleportTo(0.5, level.dimension() == FORGE ? 65.0 : 71.0, 8.5);
            player.setDeltaMovement(Vec3.ZERO);
            player.hurtMarked = true;
            player.resetFallDistance();
        }
    }

    private static void orbitTick(ServerPlayer player, ServerLevel orbit, Hero hero) {
        if (player.getY() < 30.0) {
            ServerLevel overworld = player.server.overworld();
            player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 600, 0, false, false, true));
            BlockPos back = player.getPersistentData().contains(DEPARTURE) ? BlockPos.of(player.getPersistentData().getLong(DEPARTURE)) : overworld.getSharedSpawnPos();
            travel(player, overworld, new Vec3(back.getX() + 0.5, 330.0, back.getZ() + 0.5));
            return;
        }
        if (!canLeaveAtmosphere(player, hero)) {
            return;
        }
        for (Body body : BODIES.values()) {
            double distance = player.position().distanceTo(Vec3.atCenterOf(body.center()));
            if (distance < body.radius() + 3.0 && ready(player)) {
                ServerLevel world = player.server.getLevel(body.world());
                if (world != null) {
                    prepare(world);
                    travel(player, world, new Vec3(0.5, 72.0, 8.5));
                    player.sendSystemMessage(Component.translatable("message.legacyheroes.landed." + body.name()));
                }
                return;
            }
        }
    }

    private static boolean ready(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        long now = player.server.overworld().getGameTime();
        if (data.contains(COOLDOWN) && now - data.getLong(COOLDOWN) < 60 && data.getLong(COOLDOWN) <= now) {
            return false;
        }
        data.putLong(COOLDOWN, now);
        return true;
    }

    private static void travel(ServerPlayer player, ServerLevel target, Vec3 to) {
        prepare(target);
        player.teleportTo(target, to.x, to.y, to.z, player.getYRot(), player.getXRot());
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
        player.resetFallDistance();
        target.playSound(null, BlockPos.containing(to), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 0.6F);
    }

    private static void applyGravity(ServerPlayer player, ServerLevel level) {
        AttributeInstance attribute = player.getAttribute(ForgeMod.ENTITY_GRAVITY.get());
        if (attribute == null) {
            return;
        }
        double factor = gravity(level) - 1.0;
        AttributeModifier current = attribute.getModifier(GRAVITY_ID);
        if (current != null && current.getAmount() == factor) {
            return;
        }
        if (current != null) {
            attribute.removeModifier(GRAVITY_ID);
        }
        if (factor != 0.0) {
            attribute.addTransientModifier(new AttributeModifier(GRAVITY_ID, "legacyheroes space gravity", factor, AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    // ------------------------------------------------------------ Costruzione, una volta per mondo

    private static final class Built extends SavedData {
        private boolean done;

        private static Built load(CompoundTag tag) {
            Built built = new Built();
            built.done = tag.getBoolean("Done");
            return built;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            tag.putBoolean("Done", done);
            return tag;
        }
    }

    /** Costruisce stazione, pianeti o officina la prima volta che qualcuno ci arriva. */
    public static void prepare(ServerLevel level) {
        if (!isSpace(level) || READY.contains(level)) {
            return;
        }
        Built built = level.getDataStorage().computeIfAbsent(Built::load, Built::new, "legacyheroes_built");
        if (!built.done) {
            ResourceKey<Level> dimension = level.dimension();
            if (dimension == ORBIT) {
                buildOrbit(level);
            } else if (dimension == VETRIA) {
                buildVetria(level);
            } else if (dimension == FERRALTO) {
                buildFerralto(level);
            } else {
                ForgeScene.buildHall(level, ForgeScene.HALL);
            }
            built.done = true;
            built.setDirty();
        }
        READY.add(level);
    }

    static void set(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, 2 | 16);
    }

    private static void sphere(ServerLevel level, BlockPos center, int radius, BlockState shell, BlockState core, long seed, BlockState speck) {
        int r2 = radius * radius;
        int inner = (radius - 2) * (radius - 2);
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -radius, -radius), center.offset(radius, radius, radius))) {
            int d = (int) pos.distSqr(center);
            if (d <= r2) {
                boolean outside = d > inner;
                boolean dot = Math.floorMod(pos.getX() * 31 + pos.getY() * 17 + pos.getZ() * 7 + (int) seed, 11) == 0;
                set(level, pos, outside ? (dot ? speck : shell) : core);
            }
        }
    }

    private static void ring(ServerLevel level, BlockPos center, int radius, double tilt, BlockState state) {
        for (int i = 0; i < radius * 8; i++) {
            double angle = Math.PI * 2.0 * i / (radius * 8);
            double x = Math.cos(angle) * radius;
            double z = Math.sin(angle) * radius;
            set(level, center.offset((int) Math.round(x), (int) Math.round(z * Math.sin(tilt)), (int) Math.round(z * Math.cos(tilt))), state);
        }
    }

    private static void buildOrbit(ServerLevel level) {
        // Una piccola stazione per ripartire, con il pavimento a vista sui pianeti
        for (BlockPos pos : BlockPos.betweenClosed(-4, 118, -4, 4, 118, 4)) {
            set(level, pos, Math.abs(pos.getX()) == 4 || Math.abs(pos.getZ()) == 4 ? Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState() : Blocks.GLASS.defaultBlockState());
        }
        set(level, new BlockPos(0, 117, 0), Blocks.SEA_LANTERN.defaultBlockState());
        Body vetria = BODIES.get(VETRIA);
        sphere(level, vetria.center(), vetria.radius(), Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState(), Blocks.AMETHYST_BLOCK.defaultBlockState(), 3, Blocks.CALCITE.defaultBlockState());
        ring(level, vetria.center(), vetria.radius() + 9, 0.35, Blocks.WHITE_STAINED_GLASS.defaultBlockState());
        ring(level, vetria.center(), vetria.radius() + 11, 0.35, Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState());
        Body ferralto = BODIES.get(FERRALTO);
        sphere(level, ferralto.center(), ferralto.radius(), Blocks.DEEPSLATE.defaultBlockState(), Blocks.MAGMA_BLOCK.defaultBlockState(), 5, Blocks.RAW_IRON_BLOCK.defaultBlockState());
        Body star = BODIES.get(FORGE);
        sphere(level, star.center(), star.radius(), Blocks.SHROOMLIGHT.defaultBlockState(), Blocks.GLOWSTONE.defaultBlockState(), 7, Blocks.OCHRE_FROGLIGHT.defaultBlockState());
        // Gli anelli della forgia: metallo che gira attorno alla stella morente
        for (int i = 0; i < 3; i++) {
            ring(level, star.center(), star.radius() + 6 + i * 4, 0.3 + i * 0.5, (i % 2 == 0 ? Blocks.CUT_COPPER : Blocks.IRON_BLOCK).defaultBlockState());
        }
    }

    /** Un'isola a terrazze: rilievi dolci calcolati con qualche sinusoide, uguali a ogni avvio. */
    private static int island(int x, int z, int radius) {
        double distance = Math.sqrt(x * x + z * z) / radius;
        if (distance > 1.0) {
            return -1;
        }
        double hills = 3.0 * Math.sin(x * 0.17) * Math.cos(z * 0.13) + 2.0 * Math.sin((x + z) * 0.09);
        return 64 + (int) Math.round((1.0 - distance * distance) * 6.0 + hills * (1.0 - distance));
    }

    private static void ground(ServerLevel level, int radius, BlockState top, BlockState fill, BlockState ore, int orePeriod) {
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                int height = island(x, z, radius);
                if (height < 0) {
                    continue;
                }
                int depth = 6 + (int) (10 * (1.0 - Math.sqrt(x * x + z * z) / radius));
                for (int y = height - depth; y <= height; y++) {
                    boolean seam = Math.floorMod(x * 7 + y * 13 + z * 5, orePeriod) == 0 && y < height - 1;
                    set(level, new BlockPos(x, y, z), y == height ? top : seam ? ore : fill);
                }
            }
        }
        // La piazzola di arrivo, piana
        for (BlockPos pos : BlockPos.betweenClosed(-2, 70, 6, 2, 70, 10)) {
            set(level, pos, Blocks.POLISHED_ANDESITE.defaultBlockState());
            for (int y = 71; y < 76; y++) {
                set(level, pos.atY(y), Blocks.AIR.defaultBlockState());
            }
        }
    }

    private static void chest(ServerLevel level, BlockPos pos, ItemStack... loot) {
        set(level, pos, Blocks.CHEST.defaultBlockState());
        if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
            for (int i = 0; i < loot.length; i++) {
                chest.setItem(i * 3, loot[i]);
            }
        }
    }

    private static void buildVetria(ServerLevel level) {
        ground(level, 42, Blocks.CALCITE.defaultBlockState(), Blocks.SMOOTH_BASALT.defaultBlockState(), Blocks.AMETHYST_BLOCK.defaultBlockState(), 9);
        // Guglie di cristallo, e un osservatorio diroccato con le sue scorte
        for (int i = 0; i < 9; i++) {
            double angle = i * 2.4;
            int x = (int) (Math.cos(angle) * (12 + i * 3));
            int z = (int) (Math.sin(angle) * (12 + i * 3));
            int base = island(x, z, 42);
            for (int y = 1; y <= 4 + i % 5 * 2; y++) {
                set(level, new BlockPos(x, base + y, z), (y % 3 == 0 ? Blocks.BUDDING_AMETHYST : Blocks.AMETHYST_BLOCK).defaultBlockState());
            }
        }
        BlockPos tower = new BlockPos(-14, island(-14, -12, 42), -12);
        for (BlockPos pos : BlockPos.betweenClosed(tower.offset(-3, 1, -3), tower.offset(3, 9, 3))) {
            boolean wall = Math.abs(pos.getX() - tower.getX()) == 3 || Math.abs(pos.getZ() - tower.getZ()) == 3;
            boolean broken = pos.getY() > tower.getY() + 4 + Math.floorMod(pos.getX() + pos.getZ(), 4);
            set(level, pos, wall && !broken ? Blocks.QUARTZ_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
        set(level, tower.offset(3, 1, 0), Blocks.AIR.defaultBlockState());
        set(level, tower.offset(3, 2, 0), Blocks.AIR.defaultBlockState());
        chest(level, tower.above(), new ItemStack(ModItems.URU_INGOT.get(), 3), new ItemStack(Items.GOLDEN_APPLE, 2),
                new ItemStack(Items.AMETHYST_SHARD, 16), new ItemStack(Items.ENDER_PEARL, 4));
    }

    private static void buildFerralto(ServerLevel level) {
        ground(level, 34, Blocks.COBBLED_DEEPSLATE.defaultBlockState(), Blocks.DEEPSLATE.defaultBlockState(), ModBlocks.URU_ORE.get().defaultBlockState(), 7);
        // Una miniera abbandonata, con i binari e la gabbia del montacarichi
        for (int x = -20; x <= 20; x++) {
            int height = island(x, 20, 34);
            if (height > 0) {
                set(level, new BlockPos(x, height + 1, 20), Blocks.RAIL.defaultBlockState());
            }
        }
        BlockPos lift = new BlockPos(16, island(16, -10, 34), -10);
        for (int y = 1; y <= 8; y++) {
            for (int[] corner : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) {
                set(level, lift.offset(corner[0], y, corner[1]), Blocks.IRON_BARS.defaultBlockState());
            }
        }
        chest(level, lift.above(), new ItemStack(ModItems.URU_INGOT.get(), 4), new ItemStack(Items.DIAMOND_PICKAXE),
                new ItemStack(Items.TORCH, 32));
    }

    static Villager smith(ServerLevel level, Vec3 at) {
        Villager eitri = new Villager(EntityType.VILLAGER, level, VillagerType.TAIGA);
        eitri.setVillagerData(eitri.getVillagerData().setProfession(VillagerProfession.TOOLSMITH).setLevel(5));
        eitri.setCustomName(Component.translatable("entity.legacyheroes.eitri"));
        eitri.setCustomNameVisible(true);
        eitri.setNoAi(true);
        eitri.setInvulnerable(true);
        eitri.setPersistenceRequired();
        eitri.addTag(ForgeScene.SMITH_TAG);
        eitri.moveTo(at.x, at.y, at.z, 180.0F, 0.0F);
        level.addFreshEntity(eitri);
        return eitri;
    }
}
