package com.legacyheroes.client.anim;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.block.SuitCaseBlock;
import com.legacyheroes.block.SuitGantryBlock;
import com.legacyheroes.client.render.EffectTypes;
import com.legacyheroes.client.render.HeroSuitRenderer;
import com.legacyheroes.client.render.JetRenderer;
import com.legacyheroes.item.MarkArmorItem;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.mark.Marks;
import com.legacyheroes.network.AssemblyPacket;
import com.legacyheroes.network.AssemblySyncPacket;
import com.legacyheroes.registry.ModItems;
import com.legacyheroes.suit.AssemblyTimeline;
import com.legacyheroes.suit.BodyPart;
import com.legacyheroes.suit.GantryControl;
import com.legacyheroes.suit.SuitAssembly;
import com.legacyheroes.suit.SuitParts;
import com.legacyheroes.suit.SuitPieces;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Le armature che in questo momento si stanno montando o smontando, e il disegno dei loro pezzi in viaggio. */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class AssemblyAnimations {
    /** Margine per i pacchetti in ritardo: il pezzo arrivato resta disegnato finché il server non lo indossa davvero. */
    private static final int GRACE_TICKS = 8;
    private static final float PLAYER_SCALE = 0.9375F;
    private static final DustParticleOptions TRAIL = new DustParticleOptions(new Vector3f(0.62F, 0.9F, 1.0F), 0.45F);
    private static final Map<Integer, Animation> ACTIVE = new HashMap<>();
    private static HumanoidModel<LivingEntity> neutralModel;

    static {
        SuitParts.clientPending = AssemblyAnimations::pending;
    }

    public static final class Animation {
        private final AssemblyPacket packet;
        private final Mark mark;
        private final AssemblyTimeline timeline;
        private final Map<EquipmentSlot, ItemStack> stacks = new EnumMap<>(EquipmentSlot.class);
        /** Quale angolo della pedana serve ogni sezione: scelto quando il pezzo parte, poi non cambia più. */
        private final Map<BodyPart, Integer> corners = new EnumMap<>(BodyPart.class);
        private float age;
        private float ageOld;
        private float speed = 1.0F;
        private int doneTicks;
        /** Centro della pedana che sta lavorando; scivola da una all'altra lungo la passerella. */
        private Vec3 anchor;
        private Vec3 anchorOld;

        private Animation(AssemblyPacket packet, Mark mark) {
            this.packet = packet;
            this.mark = mark;
            this.timeline = AssemblyTimeline.of(packet.method(), packet.leaving(), packet.seed());
            this.age = timeline.isReversed() ? timeline.duration() : packet.leaving() ? 0.0F : SuitAssembly.departure(packet.origin().orElse(null));
            this.ageOld = age;
            this.anchor = packet.platform().map(SuitGantryBlock::standingPoint).orElse(Vec3.ZERO);
            this.anchorOld = anchor;
            for (ArmorItem.Type type : ArmorItem.Type.values()) {
                stacks.put(type.getSlot(), new ItemStack(ModItems.markPiece(mark, type)));
            }
        }

        private void tick(LivingEntity entity) {
            ageOld = age;
            age += timeline.isReversed() ? -speed : speed;
            if (isDone()) {
                doneTicks++;
            }
            anchorOld = anchor;
            BlockPos unit = entity == null || !isGantry() ? null : GantryControl.under(entity);
            if (unit != null) {
                anchor = anchor.lerp(SuitGantryBlock.standingPoint(unit), 0.3);
            }
        }

        private boolean isDone() {
            return timeline.isReversed() ? age <= 0.0F : age >= timeline.duration();
        }

        public Mark mark() {
            return mark;
        }

        public Mark.Assembly method() {
            return packet.method();
        }

        public boolean leaving() {
            return packet.leaving();
        }

        public boolean isGantry() {
            return packet.method() == Mark.Assembly.GANTRY;
        }

        /** I pezzi si allontanano da soli, invece di ripetere il montaggio al contrario. */
        boolean isFlyingAway() {
            return leaving() && !timeline.isReversed();
        }

        AssemblyTimeline timeline() {
            return timeline;
        }

        Optional<Vec3> origin() {
            return packet.origin();
        }

        /** Da che parte guarda la teca da cui arrivano i pezzi. */
        float originYaw() {
            ClientLevel level = Minecraft.getInstance().level;
            BlockState state = level == null || packet.origin().isEmpty() ? null : level.getBlockState(BlockPos.containing(packet.origin().get()));
            return state != null && state.hasProperty(SuitCaseBlock.FACING) ? state.getValue(SuitCaseBlock.FACING).toYRot() : 0.0F;
        }

        /** true finché i pezzi di questa armatura stanno ancora rientrando in quella teca. */
        private boolean isReturningTo(BlockPos pos) {
            return leaving() && packet.origin().map(point -> BlockPos.containing(point).equals(pos)).orElse(false);
        }

        /** Tempo del montaggio: scorre all'indietro mentre l'armatura viene tolta. */
        public float age(float partialTick) {
            return Mth.lerp(partialTick, ageOld, age);
        }

        public int duration() {
            return timeline.duration();
        }

        public boolean isPaused() {
            return speed == 0.0F;
        }

        public Vec3 anchor(float partialTick) {
            return anchorOld.lerp(anchor, partialTick);
        }

        int corner(BodyPart part, float yaw) {
            return corners.computeIfAbsent(part, key -> AssemblyPaths.chooseCorner(key, yaw));
        }

        float poseWeight(float partialTick) {
            float now = age(partialTick);
            float in = Mth.clamp((timeline.isReversed() ? duration() - now : now) / 9.0F, 0.0F, 1.0F);
            float out = Mth.clamp((timeline.isReversed() ? now : duration() - now) / 9.0F, 0.0F, 1.0F);
            return isFlyingAway() ? 0.0F : HeroMotion.smooth(Math.min(in, out));
        }

        float armSpread() {
            return switch (method()) {
                case GANTRY -> 0.46F;
                case IMPLANTS, DROP -> 0.8F;
                case AUTOPILOT -> 0.24F;
                case NANO -> 0.38F;
                default -> 0.42F;
            };
        }

        /** 0 = nessun nanite, 1 = armatura completa. */
        public float nanoProgress(float partialTick) {
            return Mth.clamp(age(partialTick) / duration(), 0.0F, 1.0F);
        }

        private boolean isMounted(BodyPart part) {
            return age(Minecraft.getInstance().getFrameTime()) >= timeline.end(part);
        }
    }

    private AssemblyAnimations() {
    }

    public static void start(AssemblyPacket packet) {
        Mark mark = Marks.get(packet.mark());
        if (mark != null) {
            ACTIVE.put(packet.entityId(), new Animation(packet, mark));
        }
    }

    public static void sync(AssemblySyncPacket packet) {
        Animation animation = ACTIVE.get(packet.entityId());
        if (animation != null) {
            animation.speed = packet.speed();
            if (packet.finished()) {
                animation.age = animation.timeline.isReversed() ? 0.0F : animation.duration();
                return;
            }
            // Piccole differenze di tempo non si vedono; quelle grandi si correggono
            if (Math.abs(animation.age - packet.age()) > 3.0F) {
                animation.age = packet.age();
            }
        }
    }

    /** La teca resta vuota finché i pezzi in volo non sono arrivati. */
    public static boolean isExpectedAt(BlockPos pos) {
        return ACTIVE.values().stream().anyMatch(animation -> animation.isReturningTo(pos));
    }

    public static Animation of(Entity entity) {
        return entity == null ? null : ACTIVE.get(entity.getId());
    }

    /** I montaggi in corso sulle piattaforme, con chi ci sta sopra. */
    public static List<Map.Entry<LivingEntity, Animation>> onGantries(Level level) {
        List<Map.Entry<LivingEntity, Animation>> result = new ArrayList<>();
        ACTIVE.forEach((id, animation) -> {
            if (animation.isGantry() && level.getEntity(id) instanceof LivingEntity entity) {
                result.add(Map.entry(entity, animation));
            }
        });
        return result;
    }

    private static Set<BodyPart> pending(LivingEntity entity) {
        Animation animation = of(entity);
        if (animation == null || animation.leaving() && !animation.isGantry() && animation.method() != Mark.Assembly.NANO) {
            return Set.of();
        }
        Set<BodyPart> pending = EnumSet.noneOf(BodyPart.class);
        for (BodyPart part : BodyPart.values()) {
            if (!animation.isMounted(part)) {
                pending.add(part);
            }
        }
        return pending;
    }

    /** L'armatura normale non deve mostrare le sezioni ancora in viaggio. */
    public static boolean isHidden(Entity entity, BodyPart part) {
        Animation animation = of(entity);
        if (animation == null || animation.method() == Mark.Assembly.NANO || animation.leaving() && !animation.isGantry()) {
            return false;
        }
        return !animation.isMounted(part) || waitsForFullSize(entity, animation);
    }

    /** Una Hulkbuster resta disegnata a grandezza piena attorno al pilota finché non è completa. */
    private static boolean waitsForFullSize(Entity entity, Animation animation) {
        return animation.mark.scale() != 1.0F && entity instanceof LivingEntity living && SuitPieces.completeMark(living) != animation.mark;
    }

    static float shake(Entity entity, float partialTick) {
        Animation animation = of(entity);
        if (animation == null || animation.leaving() || animation.method() == Mark.Assembly.NANO) {
            return 0.0F;
        }
        float strength = animation.method() == Mark.Assembly.DROP ? 2.0F : 0.45F;
        float shake = 0.0F;
        for (BodyPart part : BodyPart.values()) {
            float since = animation.age(partialTick) - animation.timeline.end(part);
            if (since >= 0.0F && since < 5.0F) {
                shake = Math.max(shake, strength * (1.0F - since / 5.0F));
            }
        }
        return shake;
    }

    // ------------------------------------------------------------ Ogni tick

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || minecraft.isPaused()) {
            return;
        }
        if (minecraft.level == null) {
            ACTIVE.clear();
            return;
        }
        ACTIVE.forEach((id, animation) -> {
            LivingEntity entity = minecraft.level.getEntity(id) instanceof LivingEntity living ? living : null;
            animation.tick(entity);
            if (entity != null && !animation.isPaused()) {
                spawnParticles(minecraft.level, entity, animation);
            }
        });
        ACTIVE.values().removeIf(animation -> animation.doneTicks > GRACE_TICKS);
    }

    private static void spawnParticles(ClientLevel level, LivingEntity entity, Animation animation) {
        RandomSource random = level.random;
        if (animation.method() == Mark.Assembly.NANO) {
            // Pulviscolo di naniti attorno al fronte che avanza
            float progress = animation.nanoProgress(0.0F);
            var dust = new DustParticleOptions(new Vector3f(0.35F, 0.42F, 0.5F), 0.35F);
            for (int i = 0; i < 4 && progress < 0.95F; i++) {
                double height = 1.1 + (random.nextDouble() - 0.5) * 2.0 * progress * 1.1;
                double angle = random.nextDouble() * Mth.TWO_PI;
                level.addParticle(dust, entity.getX() + Math.cos(angle) * 0.45, entity.getY() + height,
                        entity.getZ() + Math.sin(angle) * 0.35, 0.0, 0.0, 0.0);
            }
            return;
        }
        Matrix4f base = baseMatrix(entity, animation, 1.0F, Vec3.ZERO);
        for (BodyPart part : BodyPart.values()) {
            float progress = animation.timeline.progress(part, animation.age);
            float before = animation.timeline.progress(part, animation.ageOld);
            float mounted = animation.isFlyingAway() ? 0.0F : 1.0F;
            boolean contact = (progress == mounted) != (before == mounted);
            Vector3f center = base.transformPosition(AssemblyPaths.modelCenter(part, animation.armSpread()));
            if (contact) {
                for (int i = 0; i < 16; i++) {
                    level.addParticle(ParticleTypes.ELECTRIC_SPARK, center.x, center.y, center.z, random.nextGaussian() * 0.35,
                            random.nextGaussian() * 0.35, random.nextGaussian() * 0.35);
                }
                if (animation.method() == Mark.Assembly.DROP && !animation.leaving()) {
                    level.addParticle(ParticleTypes.EXPLOSION, center.x, entity.getY() + 0.2, center.z, 0.0, 0.0, 0.0);
                }
            }
            if (progress > 0.0F && progress < 1.0F && AssemblyPaths.isSelfPropelled(animation.method())) {
                AssemblyPaths.Placement placement = AssemblyPaths.place(animation, part, progress, center, entity, 1.0F);
                level.addParticle(TRAIL, center.x + placement.offset().x, center.y + placement.offset().y,
                        center.z + placement.offset().z, 0.0, 0.0, 0.0);
            }
        }
    }

    // ------------------------------------------------------------ Disegno

    /** Dal sistema del modello a quello del mondo, con l'origine in {@code camera}. */
    private static Matrix4f baseMatrix(LivingEntity entity, Animation animation, float partialTick, Vec3 camera) {
        Vec3 feet = entity.getPosition(partialTick);
        float yaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        float scale = PLAYER_SCALE * animation.mark.scale();
        return new Matrix4f()
                .translate((float) (feet.x - camera.x), (float) (feet.y - camera.y), (float) (feet.z - camera.z))
                .rotateY((180.0F - yaw) * Mth.DEG_TO_RAD)
                .scale(-scale, -scale, scale)
                .translate(0.0F, -1.501F, 0.0F);
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || ACTIVE.isEmpty()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        for (var entry : List.copyOf(ACTIVE.entrySet())) {
            if (entry.getValue().method() != Mark.Assembly.NANO
                    && minecraft.level.getEntity(entry.getKey()) instanceof LivingEntity entity) {
                renderPieces(event, entity, entry.getValue(), buffers);
            }
        }
        buffers.endBatch();
    }

    private static void renderPieces(RenderLevelStageEvent event, LivingEntity entity, Animation animation, MultiBufferSource buffers) {
        Vec3 camera = event.getCamera().getPosition();
        float partialTick = event.getPartialTick();
        float age = animation.age(partialTick);
        boolean ownEyes = event.getCamera().getEntity() == entity && !event.getCamera().isDetached();
        Matrix4f base = baseMatrix(entity, animation, partialTick, camera);
        for (BodyPart part : BodyPart.values()) {
            float progress = animation.timeline.progress(part, age);
            // Nella teca e nell'armatura aperta i pezzi si vedono già prima di muoversi
            boolean waiting = progress <= 0.0F && !animation.leaving() && (animation.method() == Mark.Assembly.AUTOPILOT || animation.origin().isPresent());
            boolean travelling = progress > 0.0F && progress < 1.0F || waiting;
            if (ownEyes && part == BodyPart.HELMET && animation.method() == Mark.Assembly.AUTOPILOT) {
                continue;
            }
            boolean onBody;
            if (animation.isFlyingAway()) {
                onBody = progress <= 0.0F;
            } else {
                onBody = progress >= 1.0F && !isWorn(entity, animation, part);
            }
            if (travelling || onBody && !ownEyes) {
                renderPiece(event, entity, animation, part, progress, base, camera, buffers);
            }
        }
    }

    private static boolean isWorn(LivingEntity entity, Animation animation, BodyPart part) {
        return entity.getItemBySlot(part.slot).getItem() instanceof MarkArmorItem item && item.getMark() == animation.mark
                && !waitsForFullSize(entity, animation);
    }

    private static void renderPiece(RenderLevelStageEvent event, LivingEntity entity, Animation animation, BodyPart part, float progress,
                                    Matrix4f base, Vec3 camera, MultiBufferSource buffers) {
        Vector3f center = base.transformPosition(AssemblyPaths.modelCenter(part, animation.armSpread()));
        AssemblyPaths.Placement placement = AssemblyPaths.place(animation, part, progress, center, entity, event.getPartialTick());
        if (placement.scale() < 0.02F) {
            return;
        }
        Vector3f position = new Vector3f(center).add(placement.offset());
        BlockPos lightPos = BlockPos.containing(position.x + camera.x, position.y + camera.y + 0.3, position.z + camera.z);
        int light = LevelRenderer.getLightColor(entity.level(), lightPos);
        if (animation.isGantry()) {
            // I fari della pedana illuminano il lavoro
            light = LightTexture.pack(Math.max(12, LightTexture.block(light)), Math.max(8, LightTexture.sky(light)));
        }
        Matrix4f transform = new Matrix4f().translate(position).rotate(placement.rotation()).scale(placement.scale())
                .translate(-center.x, -center.y, -center.z).mul(base);

        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        poseStack.last().pose().mul(transform);
        poseStack.last().normal().mul(new Matrix3f(transform).normal());
        ItemStack stack = animation.stacks.get(part.slot);
        if (IClientItemExtensions.of(stack).getHumanoidArmorModel(entity, stack, part.slot, neutral(animation)) instanceof HeroSuitRenderer renderer) {
            // L'armatura che avvolge il pilota resta al suo posto: a muoversi sono le piastre alle spalle
            renderer.renderShell(poseStack, buffers, light, part, entity, stack, neutral(animation),
                    animation.method() == Mark.Assembly.AUTOPILOT ? 1.0F - progress : 0.0F);
        }
        poseStack.popPose();
        if (AssemblyPaths.isSelfPropelled(animation.method()) && progress > 0.0F && progress < 1.0F) {
            renderThruster(poseStack, buffers, position, placement, part, animation, event.getPartialTick());
        }
    }

    /** Ogni pezzo vola con il proprio piccolo propulsore, rivolto all'indietro. */
    private static void renderThruster(PoseStack poseStack, MultiBufferSource buffers, Vector3f position,
                                       AssemblyPaths.Placement placement, BodyPart part, Animation animation, float partialTick) {
        float distance = placement.offset().length();
        if (distance < 0.4F) {
            return;
        }
        Vector3f away = new Vector3f(placement.offset()).normalize();
        poseStack.pushPose();
        poseStack.last().pose().translate(position)
                .rotate(new Quaternionf().rotationTo(new Vector3f(0.0F, -1.0F, 0.0F), animation.leaving() ? away.negate() : away));
        JetRenderer.draw(EffectTypes.glow(buffers), poseStack.last().pose(), Math.min(1.0F, distance * 0.35F),
                0.09F, 1.1F, animation.age(partialTick) + part.ordinal() * 7.0F, JetRenderer.Palette.REPULSOR);
        poseStack.popPose();
    }

    /** Un corpo fermo con le braccia aperte, su cui i modelli delle armature copiano la posa. */
    private static HumanoidModel<LivingEntity> neutral(Animation animation) {
        if (neutralModel == null) {
            neutralModel = new HumanoidModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER));
            neutralModel.young = false;
        }
        neutralModel.rightArm.zRot = animation.armSpread();
        neutralModel.leftArm.zRot = -animation.armSpread();
        return neutralModel;
    }
}
