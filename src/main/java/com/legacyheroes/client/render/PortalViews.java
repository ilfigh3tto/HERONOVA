package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.client.ShaderPacks;
import com.legacyheroes.entity.PortalEntity;
import com.legacyheroes.network.PortalEntitiesPacket;
import com.legacyheroes.network.PortalViewPacket;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.pipeline.VertexConsumerWrapper;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/**
 * Disegna quello che c'è oltre i portali. Il server manda blocchi ed entità attorno all'uscita; qui se ne fa un piccolo mondo,
 * lo si inquadra dallo stesso punto di vista di chi guarda e lo si incolla dentro il cerchio.
 */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class PortalViews {
    private static final int MAX_VISIBLE = 2;
    private static final double RANGE = 48.0;
    private static final List<RenderType> LAYERS = List.of(RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout(), RenderType.translucent());
    private static final Map<Integer, View> VIEWS = new HashMap<>();
    private static final TextureTarget[] TARGETS = new TextureTarget[MAX_VISIBLE];
    private static final Map<Integer, Integer> SLOTS = new HashMap<>();
    private static ShaderInstance shader;

    /** Un blocco di mondo ricostruito dal pacchetto, con quello che serve a disegnarne le facce. */
    private static final class Fragment implements BlockAndTintGetter {
        private final ClientLevel level;
        private final int[] values;
        private final Biome biome;
        /** Il Nether e l'End non sono mai bui del tutto: qui la loro luce diffusa si somma a quella dei blocchi. */
        private final int glow;

        private Fragment(ClientLevel level, int[] values, Biome biome, int glow) {
            this.glow = glow;
            this.level = level;
            this.values = values;
            this.biome = biome;
        }

        private int value(BlockPos pos) {
            int x = pos.getX();
            int y = pos.getY();
            int z = pos.getZ();
            boolean inside = x >= 0 && z >= 0 && y >= 0 && x < PortalViewPacket.WIDTH && z < PortalViewPacket.WIDTH && y < PortalViewPacket.HEIGHT;
            return inside ? values[(y * PortalViewPacket.WIDTH + z) * PortalViewPacket.WIDTH + x] : 0xF0;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return Block.stateById(value(pos) >>> 8);
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public int getBrightness(LightLayer layer, BlockPos pos) {
            int light = value(pos) & 0xFF;
            return layer == LightLayer.SKY ? light >> 4 : Math.max(glow, light & 0xF);
        }

        @Override
        public int getRawBrightness(BlockPos pos, int darkening) {
            return Math.max(getBrightness(LightLayer.BLOCK, pos), getBrightness(LightLayer.SKY, pos) - darkening);
        }

        @Override
        public float getShade(Direction direction, boolean shade) {
            return level.getShade(direction, shade);
        }

        @Override
        public LevelLightEngine getLightEngine() {
            return level.getLightEngine();
        }

        @Override
        public int getBlockTint(BlockPos pos, ColorResolver resolver) {
            return resolver.getColor(biome, pos.getX(), pos.getZ());
        }

        @Override
        public int getHeight() {
            return PortalViewPacket.HEIGHT;
        }

        @Override
        public int getMinBuildHeight() {
            return 0;
        }
    }

    private static final class View {
        private Vec3 exit = Vec3.ZERO;
        /** Per ogni lato del piano del portale, un blocco di vertici per tipo di materiale. */
        private final Map<RenderType, VertexBuffer> front = new HashMap<>();
        private final Map<RenderType, VertexBuffer> back = new HashMap<>();
        private final Map<Integer, Entity> ghosts = new HashMap<>();
        private int sky = 0x7FB0FF;
        private boolean ready;

        private void clear() {
            front.values().forEach(VertexBuffer::close);
            back.values().forEach(VertexBuffer::close);
            front.clear();
            back.clear();
        }
    }

    private PortalViews() {
    }

    public static void registerShader(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), LegacyHeroes.id("portal_view"), DefaultVertexFormat.POSITION_COLOR), loaded -> shader = loaded);
    }

    // ------------------------------------------------------------ Dati dal server

    public static void receive(PortalViewPacket packet) {
        ClientLevel level = Minecraft.getInstance().level;
        if (ShaderPacks.active() || level == null || !(level.getEntity(packet.portalId()) instanceof PortalEntity portal)) {
            return;
        }
        View view = VIEWS.computeIfAbsent(packet.portalId(), id -> new View());
        view.exit = packet.exit();
        Registry<Biome> biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        Biome biome = biomes.getOptional(packet.biome()).orElseGet(() -> biomes.getOrThrow(Biomes.PLAINS));
        view.sky = skyColor(level, portal.destination(), biome);
        view.clear();
        build(view, new Fragment(level, packet.unpack(), biome, glow(portal.destination())), Vec3.directionFromRotation(0.0F, portal.getYRot()));
        view.ready = true;
    }

    private static int glow(String destination) {
        return switch (destination) {
            case "minecraft:overworld" -> 0;
            case "minecraft:the_nether" -> 8;
            default -> 7;
        };
    }

    private static int skyColor(ClientLevel level, String destination, Biome biome) {
        if (destination.equals(level.dimension().location().toString())) {
            Vec3 color = level.getSkyColor(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), 1.0F);
            return Mth.color((float) color.x, (float) color.y, (float) color.z);
        }
        return switch (destination) {
            case "minecraft:the_nether" -> biome.getFogColor();
            case "minecraft:the_end" -> 0x0B0812;
            case "legacyheroes:space" -> 0x000004;
            default -> biome.getSkyColor();
        };
    }

    private static void build(View view, Fragment world, Vec3 normal) {
        Minecraft minecraft = Minecraft.getInstance();
        RandomSource random = RandomSource.create();
        Vec3 plane = origin(view.exit).subtract(view.exit);
        for (int side = 0; side < 2; side++) {
            Map<RenderType, BufferBuilder> builders = new HashMap<>();
            PoseStack poseStack = new PoseStack();
            for (int index = 0; index < world.values.length; index++) {
                BlockPos pos = new BlockPos(index % PortalViewPacket.WIDTH, index / (PortalViewPacket.WIDTH * PortalViewPacket.WIDTH), index / PortalViewPacket.WIDTH % PortalViewPacket.WIDTH);
                BlockState state = world.getBlockState(pos);
                double distance = plane.add(Vec3.atCenterOf(pos)).dot(normal);
                if (state.isAir() || (side == 0 ? distance < -0.2 : distance > 0.2)) {
                    continue;
                }
                FluidState fluid = state.getFluidState();
                if (!fluid.isEmpty()) {
                    RenderType layer = ItemBlockRenderTypes.getRenderLayer(fluid);
                    // Il liquido scrive nel sistema della sua sezione di 16 blocchi
                    VertexConsumer consumer = new Shifted(builder(builders, layer), pos.getX() & ~15, pos.getY() & ~15, pos.getZ() & ~15);
                    minecraft.getBlockRenderer().renderLiquid(pos, world, consumer, state, fluid);
                }
                if (state.getRenderShape() != RenderShape.MODEL) {
                    continue;
                }
                var model = minecraft.getBlockRenderer().getBlockModel(state);
                random.setSeed(state.getSeed(pos));
                for (RenderType layer : model.getRenderTypes(state, random, ModelData.EMPTY)) {
                    poseStack.pushPose();
                    poseStack.translate(pos.getX(), pos.getY(), pos.getZ());
                    minecraft.getBlockRenderer().renderBatched(state, pos, world, poseStack, builder(builders, layer), true, random, ModelData.EMPTY, layer);
                    poseStack.popPose();
                }
            }
            Map<RenderType, VertexBuffer> target = side == 0 ? view.front : view.back;
            builders.forEach((layer, builder) -> {
                VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
                buffer.bind();
                buffer.upload(builder.end());
                target.put(layer, buffer);
            });
            VertexBuffer.unbind();
        }
    }

    private static BufferBuilder builder(Map<RenderType, BufferBuilder> builders, RenderType layer) {
        return builders.computeIfAbsent(layer, type -> {
            BufferBuilder created = new BufferBuilder(65_536);
            created.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
            return created;
        });
    }

    /** Sposta ogni vertice: serve ai liquidi, che ragionano per sezioni. */
    private static final class Shifted extends VertexConsumerWrapper {
        private final int x;
        private final int y;
        private final int z;

        private Shifted(VertexConsumer parent, int x, int y, int z) {
            super(parent);
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public VertexConsumer vertex(double px, double py, double pz) {
            parent.vertex(px + x, py + y, pz + z);
            return this;
        }
    }

    /** L'angolo del frammento, nel mondo d'arrivo. */
    private static Vec3 origin(Vec3 exit) {
        BlockPos center = BlockPos.containing(exit);
        return Vec3.atLowerCornerOf(center.offset(-PortalViewPacket.REACH, -PortalViewPacket.DOWN, -PortalViewPacket.REACH));
    }

    public static void receive(PortalEntitiesPacket packet) {
        ClientLevel level = Minecraft.getInstance().level;
        View view = VIEWS.get(packet.portalId());
        if (level == null || view == null) {
            return;
        }
        Set<Integer> present = new HashSet<>();
        for (PortalEntitiesPacket.Seen seen : packet.entities()) {
            present.add(seen.id());
            Entity ghost = view.ghosts.computeIfAbsent(seen.id(), id -> create(level, seen));
            if (ghost == null) {
                continue;
            }
            move(ghost, seen);
        }
        view.ghosts.keySet().retainAll(present);
    }

    private static Entity create(ClientLevel level, PortalEntitiesPacket.Seen seen) {
        Entity ghost = seen.profile().isPresent() ? new RemotePlayer(level, new GameProfile(seen.profile().get(), seen.name())) : seen.type().create(level);
        if (ghost != null) {
            ghost.moveTo(seen.position().x, seen.position().y, seen.position().z, seen.yaw(), seen.pitch());
            ghost.setOldPosAndRot();
        }
        return ghost;
    }

    private static void move(Entity ghost, PortalEntitiesPacket.Seen seen) {
        double moved = seen.position().subtract(ghost.position()).horizontalDistance();
        ghost.setOldPosAndRot();
        ghost.setPos(seen.position());
        ghost.setYRot(seen.yaw());
        ghost.setXRot(seen.pitch());
        ghost.tickCount += 2;
        if (ghost instanceof LivingEntity living) {
            living.yHeadRotO = living.yHeadRot;
            living.yBodyRotO = living.yBodyRot;
            living.yHeadRot = seen.headYaw();
            living.yBodyRot = Mth.rotLerp(0.5F, living.yBodyRot, seen.headYaw());
            living.walkAnimation.update(Math.min(1.0F, (float) moved * 2.0F), 0.6F);
            for (int i = 0; i < seen.equipment().size(); i++) {
                living.setItemSlot(EquipmentSlot.values()[i], seen.equipment().get(i));
            }
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        ClientLevel level = Minecraft.getInstance().level;
        VIEWS.entrySet().removeIf(entry -> {
            boolean gone = level == null || !(level.getEntity(entry.getKey()) instanceof PortalEntity);
            if (gone) {
                entry.getValue().clear();
            }
            return gone;
        });
    }

    // ------------------------------------------------------------ Disegno

    /** Il tipo di disegno che incolla l'altra parte nel cerchio, oppure null se non c'è nulla da mostrare. */
    static RenderType screen(PortalEntity portal) {
        Integer slot = SLOTS.get(portal.getId());
        return slot == null || shader == null ? null : Screen.TYPES[slot];
    }

    private static final class Screen extends RenderStateShard {
        private static final RenderType[] TYPES = new RenderType[MAX_VISIBLE];

        static {
            for (int i = 0; i < MAX_VISIBLE; i++) {
                int slot = i;
                TYPES[i] = RenderType.create(LegacyHeroes.MOD_ID + ":portal_view_" + i, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 512, false, false,
                        RenderType.CompositeState.builder()
                                .setShaderState(new ShaderStateShard(() -> shader))
                                .setTexturingState(new TexturingStateShard("portal_view", () -> RenderSystem.setShaderTexture(0, TARGETS[slot].getColorTextureId()), () -> { }))
                                .setCullState(NO_CULL)
                                .createCompositeState(false));
            }
        }

        private Screen() {
            super("", () -> { }, () -> { });
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) {
            return;
        }
        SLOTS.clear();
        Minecraft minecraft = Minecraft.getInstance();
        if (VIEWS.isEmpty() || minecraft.level == null || shader == null || ShaderPacks.active()) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        List<PortalEntity> visible = VIEWS.entrySet().stream().filter(entry -> entry.getValue().ready)
                .map(entry -> minecraft.level.getEntity(entry.getKey())).filter(PortalEntity.class::isInstance).map(PortalEntity.class::cast)
                .filter(portal -> portal != null && portal.position().distanceTo(camera) < RANGE && portal.openness(event.getPartialTick()) > 0.05F
                        && event.getFrustum().isVisible(portal.getBoundingBox().inflate(1.0)))
                .sorted(Comparator.comparingDouble(portal -> portal.position().distanceToSqr(camera))).limit(MAX_VISIBLE).toList();
        for (int slot = 0; slot < visible.size(); slot++) {
            renderView(event, visible.get(slot), slot, camera);
            SLOTS.put(visible.get(slot).getId(), slot);
        }
        if (!visible.isEmpty()) {
            minecraft.getMainRenderTarget().bindWrite(true);
        }
    }

    private static void renderView(RenderLevelStageEvent event, PortalEntity portal, int slot, Vec3 camera) {
        Minecraft minecraft = Minecraft.getInstance();
        View view = VIEWS.get(portal.getId());
        RenderTarget main = minecraft.getMainRenderTarget();
        if (TARGETS[slot] == null) {
            TARGETS[slot] = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        } else if (TARGETS[slot].width != main.width || TARGETS[slot].height != main.height) {
            TARGETS[slot].resize(main.width, main.height, Minecraft.ON_OSX);
        }
        TextureTarget target = TARGETS[slot];
        target.setClearColor((view.sky >> 16 & 0xFF) / 255.0F, (view.sky >> 8 & 0xFF) / 255.0F, (view.sky & 0xFF) / 255.0F, 1.0F);
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);

        Vec3 portalPosition = portal.getPosition(event.getPartialTick());
        Vec3 eye = camera.subtract(portalPosition).add(view.exit);
        Vec3 corner = origin(view.exit).subtract(eye);
        Matrix4f modelView = new Matrix4f(event.getPoseStack().last().pose()).translate((float) corner.x, (float) corner.y, (float) corner.z);
        Vec3 normal = Vec3.directionFromRotation(0.0F, portal.getYRot());
        boolean behind = camera.subtract(portalPosition).dot(normal) > 0.0;

        float fogStart = RenderSystem.getShaderFogStart();
        float fogEnd = RenderSystem.getShaderFogEnd();
        RenderSystem.setShaderFogStart(90.0F);
        RenderSystem.setShaderFogEnd(140.0F);
        Map<RenderType, VertexBuffer> meshes = behind ? view.back : view.front;
        for (RenderType layer : LAYERS) {
            if (layer == RenderType.translucent()) {
                ghosts(event, view, eye, normal.scale(behind ? -1.0 : 1.0));
                target.bindWrite(false);
            }
            VertexBuffer mesh = meshes.get(layer);
            if (mesh == null) {
                continue;
            }
            layer.setupRenderState();
            target.bindWrite(false);
            ShaderInstance active = RenderSystem.getShader();
            if (active != null && active.CHUNK_OFFSET != null) {
                active.CHUNK_OFFSET.set(0.0F, 0.0F, 0.0F);
            }
            mesh.bind();
            mesh.drawWithShader(modelView, event.getProjectionMatrix(), active);
            VertexBuffer.unbind();
            layer.clearRenderState();
        }
        RenderSystem.setShaderFogStart(fogStart);
        RenderSystem.setShaderFogEnd(fogEnd);
    }

    private static void ghosts(RenderLevelStageEvent event, View view, Vec3 eye, Vec3 inside) {
        Minecraft minecraft = Minecraft.getInstance();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        PoseStack poseStack = new PoseStack();
        poseStack.mulPoseMatrix(event.getPoseStack().last().pose());
        // Le posizioni arrivano ogni due tick
        float partialTick = (minecraft.level.getGameTime() % 2 + event.getPartialTick()) / 2.0F;
        EntityRenderDispatcher dispatcher = minecraft.getEntityRenderDispatcher();
        dispatcher.setRenderShadow(false);
        for (Entity ghost : view.ghosts.values()) {
            if (ghost == null || ghost.position().subtract(view.exit).dot(inside) < 0.1) {
                continue;
            }
            Vec3 position = ghost.getPosition(partialTick).subtract(eye);
            dispatcher.render(ghost, position.x, position.y, position.z, ghost.getViewYRot(partialTick), partialTick, poseStack, buffers, LightTexture.pack(8, 12));
        }
        buffers.endBatch();
        dispatcher.setRenderShadow(true);
    }
}
