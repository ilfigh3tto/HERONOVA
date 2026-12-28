package com.legacyheroes.hero;

import com.legacyheroes.network.BifrostBeamPacket;
import com.legacyheroes.network.BifrostScreenPacket;
import com.legacyheroes.network.HeroAnimationPacket;
import com.legacyheroes.network.ModNetwork;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** I viaggi di Stormbreaker: il raggio avvolge Thor, poi lo deposita nel punto scelto, anche in un altro mondo. */
public final class BifrostTravel {
    public static final int MAX_NAME_LENGTH = 24;
    private static final int MAX_PLACES = 24;
    private static final int DEPARTURE_TICKS = 26;
    private static final int ARRIVAL_TICKS = 34;
    private static final double VISIBLE_DISTANCE = 192.0;
    private static final int VERTICAL_SEARCH = 32;
    /** Colonne provate attorno alla meta quando sotto c'è il vuoto o la lava. */
    private static final int SEARCH_RINGS = 3;
    private static final int SEARCH_STEP = 8;
    private static final String PLACES = "legacyheroes_bifrost_places";
    private static final String LAST_DEPARTURE = "legacyheroes_bifrost_last";
    private static final String LAST_PORTAL = "legacyheroes_portal_last";
    private static final Map<UUID, Trip> TRIPS = new HashMap<>();

    private static final class Trip {
        private final ServerLevel level;
        private final Vec3 destination;
        private int age;

        private Trip(ServerLevel level, Vec3 destination) {
            this.level = level;
            this.destination = destination;
        }
    }

    private BifrostTravel() {
    }

    public static boolean isTravelling(ServerPlayer player) {
        return TRIPS.containsKey(player.getUUID());
    }

    public static void forget(ServerPlayer player) {
        TRIPS.remove(player.getUUID());
    }

    private static boolean fail(ServerPlayer player, String message) {
        player.displayClientMessage(Component.translatable("message.legacyheroes." + message), true);
        return false;
    }

    // ------------------------------------------------------------ Schermata

    public static void openScreen(ServerPlayer player) {
        List<ResourceLocation> dimensions = player.server.levelKeys().stream().map(ResourceKey::location)
                .sorted(Comparator.comparing((ResourceLocation id) -> !id.getNamespace().equals("minecraft"))
                        .thenComparing(ResourceLocation::toString))
                .toList();
        ModNetwork.sendTo(player, new BifrostScreenPacket(dimensions, places(player),
                Heroes.DOCTOR_STRANGE.isWornBy(player)));
    }

    public static List<BifrostPlace> places(ServerPlayer player) {
        List<BifrostPlace> places = new ArrayList<>();
        ServerLevel overworld = player.server.overworld();
        if (player.getRespawnPosition() != null) {
            places.add(new BifrostPlace(BifrostPlace.Kind.HOME, "", player.getRespawnDimension().location(), player.getRespawnPosition()));
        }
        places.add(new BifrostPlace(BifrostPlace.Kind.SPAWN, "", overworld.dimension().location(), overworld.getSharedSpawnPos()));
        for (ResourceKey<Level> world : SpaceTravel.WORLDS) {
            places.add(new BifrostPlace(BifrostPlace.Kind.SPAWN, "", world.location(), new BlockPos(0, world == SpaceTravel.ORBIT ? 119 : 71, world == SpaceTravel.ORBIT ? 0 : 8)));
        }
        CompoundTag memory = memory(player);
        if (memory.contains(LAST_DEPARTURE)) {
            places.add(BifrostPlace.load(BifrostPlace.Kind.LAST, memory.getCompound(LAST_DEPARTURE)));
        }
        for (Tag element : memory.getList(PLACES, Tag.TAG_COMPOUND)) {
            places.add(BifrostPlace.load(BifrostPlace.Kind.SAVED, (CompoundTag) element));
        }
        places.removeIf(Objects::isNull);
        return places;
    }

    static void rememberPortal(ServerPlayer player, ServerLevel level, Vec3 landing) {
        memory(player).put(LAST_PORTAL, new BifrostPlace(BifrostPlace.Kind.LAST, "", level.dimension().location(), BlockPos.containing(landing)).save());
    }

    /** L'ultima meta di un portale; chi non ne ha mai aperto uno spedisce tutti al punto di partenza del mondo. */
    static GlobalPos lastPortal(ServerPlayer player) {
        CompoundTag memory = memory(player);
        BifrostPlace place = memory.contains(LAST_PORTAL) ? BifrostPlace.load(BifrostPlace.Kind.LAST, memory.getCompound(LAST_PORTAL)) : null;
        ServerLevel overworld = player.server.overworld();
        return place == null ? GlobalPos.of(overworld.dimension(), overworld.getSharedSpawnPos())
                : GlobalPos.of(ResourceKey.create(Registries.DIMENSION, place.dimension()), place.position());
    }

    /** Questi dati sopravvivono alla morte del giocatore. */
    private static CompoundTag memory(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        if (!data.contains(Player.PERSISTED_NBT_TAG)) {
            data.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        }
        return data.getCompound(Player.PERSISTED_NBT_TAG);
    }

    public static void editPlace(ServerPlayer player, String name, boolean remove) {
        String clean = name.strip();
        if (clean.isEmpty() || clean.length() > MAX_NAME_LENGTH || !canTravel(player)) {
            return;
        }
        CompoundTag memory = memory(player);
        ListTag list = memory.getList(PLACES, Tag.TAG_COMPOUND);
        list.removeIf(element -> ((CompoundTag) element).getString("Name").equals(clean));
        if (!remove) {
            if (list.size() >= MAX_PLACES) {
                fail(player, "bifrost_full");
                return;
            }
            list.add(new BifrostPlace(BifrostPlace.Kind.SAVED, clean, player.level().dimension().location(),
                    player.blockPosition()).save());
        }
        memory.put(PLACES, list);
        openScreen(player);
    }

    private static boolean canTravel(ServerPlayer player) {
        return Heroes.THOR.isWornBy(player) || Heroes.DOCTOR_STRANGE.isWornBy(player);
    }

    // ------------------------------------------------------------ Partenza

    /** @param surface true per arrivare sul terreno, ignorando la quota indicata */
    public static boolean request(ServerPlayer player, ResourceLocation dimension, double x, double y, double z, boolean surface) {
        boolean finite = Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z);
        if (!finite || !player.isAlive() || player.isSpectator()
                || !Heroes.THOR.canOpenBifrost(player) && !Heroes.DOCTOR_STRANGE.canOpenPortal(player)) {
            return false;
        }
        ServerLevel level = player.server.getLevel(ResourceKey.create(Registries.DIMENSION, dimension));
        if (level == null) {
            return fail(player, "bifrost_no_world");
        }
        if (!level.getWorldBorder().isWithinBounds(x, z)) {
            return fail(player, "bifrost_border");
        }
        SpaceTravel.prepare(level);
        Vec3 landing = surface ? surfaceNear(level, x, z) : freeSpot(player, level, x, y, z);
        if (landing == null) {
            return fail(player, surface ? "bifrost_no_ground" : "bifrost_blocked");
        }
        if (Heroes.DOCTOR_STRANGE.isWornBy(player)) {
            // Lo stesso atlante serve allo sling ring, che apre una porta invece di un raggio
            Heroes.DOCTOR_STRANGE.openPortal(player, level, landing);
            return true;
        }
        start(player, level, landing);
        Heroes.THOR.startBifrostCooldown(player);
        return true;
    }

    static void start(ServerPlayer player, ServerLevel level, Vec3 destination) {
        TRIPS.put(player.getUUID(), new Trip(level, destination));
        beam(player.serverLevel(), player.position(), DEPARTURE_TICKS + 10);
        ModNetwork.sendToTracking(player, new HeroAnimationPacket(player.getId(), "bifrost"));
        sound(player.serverLevel(), player.position(), SoundEvents.BEACON_ACTIVATE, 0.7F);
        sound(player.serverLevel(), player.position(), SoundEvents.TRIDENT_THUNDER, 1.6F);
    }

    static void tick(ServerPlayer player) {
        Trip trip = TRIPS.get(player.getUUID());
        if (trip == null) {
            return;
        }
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        if (++trip.age % 6 == 0) {
            sound(player.serverLevel(), player.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0F + trip.age * 0.03F);
        }
        if (trip.age >= DEPARTURE_TICKS) {
            TRIPS.remove(player.getUUID());
            arrive(player, trip);
        }
    }

    private static void arrive(ServerPlayer player, Trip trip) {
        CompoundTag departure = new BifrostPlace(BifrostPlace.Kind.LAST, "", player.level().dimension().location(),
                player.blockPosition()).save();
        memory(player).put(LAST_DEPARTURE, departure);
        player.stopRiding();
        player.teleportTo(trip.level, trip.destination.x, trip.destination.y, trip.destination.z, player.getYRot(), player.getXRot());
        player.resetFallDistance();
        beam(trip.level, trip.destination, ARRIVAL_TICKS);
        ModNetwork.sendToTracking(player, new HeroAnimationPacket(player.getId(), "bifrost_arrive"));
        sound(trip.level, trip.destination, SoundEvents.TRIDENT_THUNDER, 1.2F);
        sound(trip.level, trip.destination, SoundEvents.BEACON_DEACTIVATE, 1.4F);
    }

    private static void beam(ServerLevel level, Vec3 position, int duration) {
        ModNetwork.sendNear(level, position, VISIBLE_DISTANCE, new BifrostBeamPacket(position, duration));
    }

    private static void sound(ServerLevel level, Vec3 position, SoundEvent sound, float pitch) {
        level.playSound(null, position.x, position.y, position.z, sound, SoundSource.PLAYERS, 2.0F, pitch);
    }

    // ------------------------------------------------------------ Dove atterrare

    /** Il punto esatto richiesto; se è dentro la roccia, il più vicino libero sulla stessa verticale. */
    public static Vec3 freeSpot(ServerPlayer player, ServerLevel level, double x, double y, double z) {
        // Senza il chunk caricato il gioco direbbe che è tutto libero
        level.getChunk(BlockPos.containing(x, 0.0, z));
        double clamped = Mth.clamp(y, level.getMinBuildHeight() + 1, level.getMaxBuildHeight() + 64);
        for (int distance = 0; distance <= VERTICAL_SEARCH; distance++) {
            for (int sign = 1; sign >= -1; sign -= 2) {
                Vec3 spot = new Vec3(x, distance == 0 ? clamped : Math.floor(clamped) + distance * sign, z);
                AABB body = player.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(spot);
                if (spot.y > level.getMinBuildHeight() && level.noCollision(body) && !level.containsAnyLiquid(body.inflate(-0.1))) {
                    return spot;
                }
            }
        }
        return null;
    }

    /** Cerca il terreno a spirale: nell'End e nel Nether la prima colonna può essere vuota o piena di lava. */
    public static Vec3 surfaceNear(ServerLevel level, double x, double z) {
        for (int ring = 0; ring <= SEARCH_RINGS; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
                        continue;
                    }
                    Vec3 ground = groundAt(level, x + dx * SEARCH_STEP, z + dz * SEARCH_STEP);
                    if (ground != null) {
                        return ground;
                    }
                }
            }
        }
        return null;
    }

    private static Vec3 groundAt(ServerLevel level, double x, double z) {
        BlockPos column = BlockPos.containing(x, 0.0, z);
        level.getChunk(column);
        int top = level.dimensionType().hasCeiling()
                ? level.getMinBuildHeight() + level.dimensionType().logicalHeight() - 6
                : level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ()) + 1;
        for (int y = top; y > level.getMinBuildHeight(); y--) {
            BlockPos feet = column.atY(y);
            boolean free = isOpen(level, feet) && isOpen(level, feet.above());
            BlockState floor = level.getBlockState(feet.below());
            boolean support = floor.isFaceSturdy(level, feet.below(), Direction.UP) || floor.getFluidState().is(FluidTags.WATER);
            if (free && support && !floor.is(Blocks.MAGMA_BLOCK)) {
                return new Vec3(x, y, z);
            }
        }
        return null;
    }

    private static boolean isOpen(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty() && !state.is(BlockTags.FIRE);
    }
}
