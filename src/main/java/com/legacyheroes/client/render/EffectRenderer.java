package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.client.anim.HeroMotion;
import com.legacyheroes.hero.Attack;
import com.legacyheroes.hero.Combat;
import com.legacyheroes.hero.DoctorStrangeHero;
import com.legacyheroes.hero.Hero;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.hero.ThorHero;
import com.legacyheroes.hero.TimeField;
import com.legacyheroes.item.SuitData;
import com.legacyheroes.network.EffectKind;
import com.legacyheroes.network.EffectPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Magie, ragnatele e onde d'urto: tutto ciò che dura qualche istante e non è un raggio. */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class EffectRenderer {
    private static final RenderType MANDALA = EffectTypes.textured(LegacyHeroes.id("textures/effect/mandala.png"));
    private static final RenderType SEAL = EffectTypes.textured(LegacyHeroes.id("textures/effect/mandala_seal.png"));
    private static final RenderType CLOCK = EffectTypes.textured(LegacyHeroes.id("textures/effect/time_ring.png"));
    private static final int ORANGE = 0xFF9A2E;
    private static final int PALE = 0xFFE6B0;
    private static final List<Effect> EFFECTS = new ArrayList<>();
    /** Impedisce che le copie di Strange disegnino a loro volta altre copie. */
    private static boolean drawingClones;

    private record Rubble(BlockState state, Vec3 start, Vec3 velocity, float size, float spin) {
    }

    private static final class Effect {
        private final EffectPacket packet;
        private final ClientLevel level;
        private final List<Rubble> rubble = new ArrayList<>();
        private int age;

        private Effect(EffectPacket packet, ClientLevel level) {
            this.packet = packet;
            this.level = level;
        }
    }

    private EffectRenderer() {
    }

    public static void add(EffectPacket packet) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        Effect effect = new Effect(packet, level);
        EFFECTS.add(effect);
        switch (packet.kind()) {
            case DEBRIS -> breakGround(effect);
            case TIME_FIELD -> TimeField.add(level, packet.position(), packet.size(), packet.duration());
            case CLONES -> puff(level, packet);
            default -> { }
        }
    }

    private static void puff(ClientLevel level, EffectPacket packet) {
        for (int i = 0; i < Math.round(packet.size()); i++) {
            Vec3 spot = packet.position().add(DoctorStrangeHero.cloneOffset(i, Math.round(packet.size()), level.getGameTime()));
            for (int j = 0; j < 8; j++) {
                level.addParticle(ParticleTypes.FLAME, spot.x, spot.y + 1.0, spot.z, level.random.nextGaussian() * 0.06,
                        level.random.nextGaussian() * 0.06, level.random.nextGaussian() * 0.06);
            }
        }
    }

    /** Solleva pezzi del terreno vero, scelti sotto il punto dell'impatto. */
    private static void breakGround(Effect effect) {
        RandomSource random = effect.level.random;
        float radius = effect.packet.size();
        int count = Math.round(8 + radius * 7);
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Mth.TWO_PI;
            double distance = radius * Math.sqrt(random.nextDouble());
            Vec3 spot = effect.packet.position().add(Math.cos(angle) * distance, 0.0, Math.sin(angle) * distance);
            BlockPos pos = BlockPos.containing(spot.x, spot.y - 0.4, spot.z);
            for (int depth = 0; depth < 3 && effect.level.getBlockState(pos).getRenderShape() != RenderShape.MODEL; depth++) {
                pos = pos.below();
            }
            BlockState state = effect.level.getBlockState(pos);
            if (state.isAir() || state.getRenderShape() != RenderShape.MODEL) {
                continue;
            }
            double outward = 0.05 + 0.14 * random.nextDouble();
            Vec3 velocity = new Vec3(Math.cos(angle) * outward, 0.22 + 0.34 * random.nextDouble() * (1.3 - distance / radius), Math.sin(angle) * outward);
            effect.rubble.add(new Rubble(state, new Vec3(spot.x, pos.getY() + 0.8, spot.z), velocity, 0.22F + 0.42F * random.nextFloat(), random.nextFloat() * 14.0F - 7.0F));
            for (int j = 0; j < 2; j++) {
                effect.level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), spot.x, pos.getY() + 1.1, spot.z,
                        velocity.x * 10.0, 3.0 + random.nextDouble() * 4.0, velocity.z * 10.0);
            }
            if (i % 3 == 0) {
                effect.level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, spot.x, pos.getY() + 1.1, spot.z, velocity.x * 0.3, 0.02, velocity.z * 0.3);
            }
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (event.phase == TickEvent.Phase.END && !minecraft.isPaused()) {
            EFFECTS.removeIf(effect -> effect.level != minecraft.level || ++effect.age >= effect.packet.duration());
            for (Effect effect : EFFECTS) {
                if (effect.packet.kind() == EffectKind.TIME_FIELD) {
                    motes(effect);
                }
            }
        }
    }

    private static void motes(Effect effect) {
        RandomSource random = effect.level.random;
        for (int i = 0; i < 5; i++) {
            Vec3 spot = effect.packet.position().add((random.nextDouble() - 0.5) * 24.0, random.nextDouble() * 6.0 - 1.0, (random.nextDouble() - 0.5) * 24.0);
            effect.level.addParticle(new DustParticleOptions(new Vector3f(0.3F, 1.0F, 0.5F), 0.7F), spot.x, spot.y, spot.z, 0.0, 0.0, 0.0);
        }
    }

    // ------------------------------------------------------------ Disegno

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        Vec3 camera = event.getCamera().getPosition();
        float partialTick = event.getPartialTick();
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            for (Effect effect : EFFECTS) {
                switch (effect.packet.kind()) {
                    case CLONES -> clones(event, effect, buffers, camera, partialTick);
                    case DEBRIS -> rubble(event, effect, buffers, camera, partialTick);
                    default -> { }
                }
            }
            buffers.endBatch();
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            for (Effect effect : EFFECTS) {
                draw(effect, new Matrix4f(event.getPoseStack().last().pose()), camera, buffers, partialTick);
            }
            for (Player player : minecraft.level.players()) {
                hands(player, new Matrix4f(event.getPoseStack().last().pose()), camera, buffers, partialTick, event.getCamera());
            }
            for (RenderType type : new RenderType[]{MANDALA, SEAL, CLOCK, EffectTypes.VEIL, EffectTypes.GLOW}) {
                buffers.endBatch(type);
            }
        }
    }

    private static Matrix4f at(Matrix4f view, Vec3 camera, Vec3 position) {
        return new Matrix4f(view).translate((float) (position.x - camera.x), (float) (position.y - camera.y), (float) (position.z - camera.z));
    }

    /** Ruota il sistema in modo che +Y guardi lungo la direzione: dischi e anelli stanno sul piano XZ. */
    private static Matrix4f facing(Matrix4f matrix, Vec3 direction) {
        return new Matrix4f(matrix).rotate(new Quaternionf().rotationTo(new Vector3f(0.0F, 1.0F, 0.0F), direction.normalize().toVector3f()));
    }

    private static void quad(VertexConsumer consumer, Matrix4f matrix, float size, float turn, int color, float alpha) {
        Matrix4f turned = new Matrix4f(matrix).rotateY(turn);
        EffectTypes.vertex(consumer, turned, -size, 0.0F, -size, color, alpha, 0.0F, 0.0F);
        EffectTypes.vertex(consumer, turned, -size, 0.0F, size, color, alpha, 0.0F, 1.0F);
        EffectTypes.vertex(consumer, turned, size, 0.0F, size, color, alpha, 1.0F, 1.0F);
        EffectTypes.vertex(consumer, turned, size, 0.0F, -size, color, alpha, 1.0F, 0.0F);
    }

    private static void draw(Effect effect, Matrix4f view, Vec3 camera, MultiBufferSource buffers, float partialTick) {
        EffectPacket packet = effect.packet;
        float age = effect.age + partialTick;
        float left = packet.duration() - age;
        Entity entity = packet.entityId() == 0 ? null : effect.level.getEntity(packet.entityId());
        Vec3 position = entity == null ? packet.position() : entity.getPosition(partialTick);
        Matrix4f matrix = at(view, camera, position);
        switch (packet.kind()) {
            case MANDALA -> {
                float grow = overshoot(Math.min(1.0F, age / 5.0F));
                float alpha = Math.min(1.0F, left / 5.0F);
                mandala(buffers, facing(matrix, packet.direction()), packet.size() * grow, age, packet.color(), alpha);
            }
            case TIME_FIELD -> timeField(buffers, at(view, camera, packet.position()), packet, age, left);
            case WEB_COCOON -> cocoon(buffers, matrix, entity, left);
            case CYTTORAK_BANDS -> bands(buffers, matrix, entity, age, left);
            case WEB_NET -> net(buffers, matrix, packet.size(), age, left);
            case SHOCK_RINGS -> shockRings(buffers, facing(matrix, packet.direction()), packet, age);
            case SPIDER_SENSE -> spiderSense(buffers, matrix, entity, age, left);
            default -> { }
        }
    }

    private static float overshoot(float value) {
        float shifted = value - 1.0F;
        return 1.0F + 2.4F * shifted * shifted * shifted + 1.4F * shifted * shifted;
    }

    /** Un cerchio magico: due disegni che ruotano in versi opposti, un bordo vivo e le scintille che ne escono. */
    static void mandala(MultiBufferSource buffers, Matrix4f plane, float size, float time, int color, float alpha) {
        quad(buffers.getBuffer(MANDALA), plane, size, time * 0.06F, color, alpha);
        quad(buffers.getBuffer(SEAL), new Matrix4f(plane).translate(0.0F, 0.04F * size, 0.0F), size * 0.62F, -time * 0.09F, PALE, alpha * 0.9F);
        VertexConsumer glow = buffers.getBuffer(EffectTypes.GLOW);
        EffectTypes.ring(glow, plane, 0.0F, size * 0.97F, size * 0.05F, color, 0.8F * alpha);
        EffectTypes.disc(glow, plane, 0.0F, size * 0.9F, color, 0.16F * alpha);
        for (int i = 0; i < 10; i++) {
            // Scintille tangenti al bordo, come trucioli di una mola
            float angle = time * 0.11F + i * 2.39996F;
            float run = (time * 0.09F + i * 0.37F) % 1.0F;
            float x = Mth.cos(angle) * size;
            float z = Mth.sin(angle) * size;
            float tangentX = -Mth.sin(angle) * size * (0.12F + 0.3F * run);
            float tangentZ = Mth.cos(angle) * size * (0.12F + 0.3F * run);
            streak(glow, plane, x * (1.0F + 0.12F * run), 0.0F, z * (1.0F + 0.12F * run), tangentX, 0.0F, tangentZ, 0.018F * size, PALE, alpha * (1.0F - run));
        }
    }

    private static void streak(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, float dx, float dy, float dz,
                               float width, int color, float alpha) {
        EffectTypes.vertex(consumer, matrix, x, y - width, z, color, alpha);
        EffectTypes.vertex(consumer, matrix, x, y + width, z, color, alpha);
        EffectTypes.vertex(consumer, matrix, x + dx, y + dy + width, z + dz, color, 0.0F);
        EffectTypes.vertex(consumer, matrix, x + dx, y + dy - width, z + dz, color, 0.0F);
        EffectTypes.vertex(consumer, matrix, x - width, y, z - width, color, alpha);
        EffectTypes.vertex(consumer, matrix, x + width, y, z + width, color, alpha);
        EffectTypes.vertex(consumer, matrix, x + dx + width, y + dy, z + dz + width, color, 0.0F);
        EffectTypes.vertex(consumer, matrix, x + dx - width, y + dy, z + dz - width, color, 0.0F);
    }

    // ------------------------------------------------------------ Mani

    /** I cerchi alle mani di Strange in guardia o con lo scudo, e il bagliore nel palmo di chi sta caricando. */
    private static void hands(Player player, Matrix4f view, Vec3 camera, MultiBufferSource buffers, float partialTick, net.minecraft.client.Camera eye) {
        Hero hero = Heroes.wornBy(player);
        if (hero == null || player.isInvisible()) {
            return;
        }
        HeroMotion motion = HeroMotion.of(player);
        float aim = motion.aim(partialTick);
        Attack attack = hero.attack(player, motion.phase() == Combat.Phase.HEAVY);
        float charge = attack == null ? 0.0F : attack.charge(motion.chargeTicks(partialTick));
        float time = player.tickCount + partialTick;
        boolean ownEyes = eye.getEntity() == player && !eye.isDetached();
        Vec3 look = player.getViewVector(partialTick);
        Vec3 right = Vec3.directionFromRotation(0.0F, player.getViewYRot(partialTick) + 90.0F);
        Vec3 shoulders = player.getEyePosition(partialTick).add(0.0, ownEyes ? -0.42 : -0.32, 0.0);
        float scale = hero.scale(player);
        if (hero == Heroes.DOCTOR_STRANGE) {
            boolean shield = SuitData.isShielded(player.getItemBySlot(EquipmentSlot.CHEST));
            float strength = Math.max(aim, shield ? 1.0F : 0.0F);
            if (strength > 0.02F) {
                float size = shield ? (ownEyes ? 0.5F : 0.78F) : 0.3F + 0.45F * charge;
                for (int side = -1; side <= 1; side += 2) {
                    Vec3 hand = shoulders.add(look.scale(shield ? 0.95 : 0.85)).add(right.scale(side * (shield ? 0.62 : 0.36 + 0.2 * charge)));
                    Vec3 normal = look.add(right.scale(side * 0.25));
                    mandala(buffers, facing(at(view, camera, hand), normal), size * strength, time + side * 40.0F, ORANGE, strength * (ownEyes ? 0.6F : 1.0F));
                }
            }
            if (motion.power().equals("time_stone")) {
                timeRings(buffers, at(view, camera, player.getPosition(partialTick)), motion.powerWeight(partialTick), time);
            }
            return;
        }
        if (charge <= 0.02F || hero != Heroes.IRON_MAN && hero != Heroes.THOR) {
            return;
        }
        boolean both = motion.phase() == Combat.Phase.HEAVY && hero == Heroes.IRON_MAN;
        int color = hero == Heroes.IRON_MAN ? 0x58CCFF : ThorHero.isOvercharged(player) ? 0xFFC030 : 0x86A8FF;
        for (int side = both ? -1 : 1; side <= 1; side += 2) {
            Vec3 palm = shoulders.add(look.scale(0.82 * scale)).add(right.scale(0.34 * side * scale));
            Matrix4f spot = at(view, camera, palm);
            float pulse = 1.0F + 0.15F * Mth.sin(time * 1.9F);
            for (int i = 0; i < 3; i++) {
                EffectTypes.disc(buffers.getBuffer(EffectTypes.GLOW), new Matrix4f(spot).rotateX(i * 1.05F).rotateZ(i * 1.57F), 0.0F,
                        (0.08F + 0.2F * charge) * pulse * scale, i == 0 ? 0xFFFFFF : color, 0.35F + 0.5F * charge);
            }
            // Anelli che si stringono sul palmo mentre l'energia si raccoglie
            float gather = 1.0F - (time * 0.12F) % 1.0F;
            EffectTypes.ring(buffers.getBuffer(EffectTypes.GLOW), facing(spot, look), 0.0F, (0.12F + 0.4F * gather) * scale, 0.02F, color, charge * (1.0F - gather));
        }
    }

    // ------------------------------------------------------------ Doctor Strange

    private static void timeRings(MultiBufferSource buffers, Matrix4f body, float strength, float time) {
        if (strength <= 0.0F) {
            return;
        }
        // I bracciali verdi attorno agli avambracci e l'Occhio aperto sul petto
        for (int i = 0; i < 4; i++) {
            Matrix4f ring = new Matrix4f(body).translate(0.0F, 1.12F + 0.05F * i, 0.0F).rotateY(time * 0.04F * (i % 2 == 0 ? 1 : -1)).rotateX(0.35F * Mth.sin(time * 0.05F + i));
            quad(buffers.getBuffer(CLOCK), ring, (0.75F + 0.22F * i) * strength, time * 0.05F * (i % 2 == 0 ? 1 : -1), 0x45FF7A, 0.85F * strength);
        }
        EffectTypes.disc(buffers.getBuffer(EffectTypes.GLOW), new Matrix4f(body).translate(0.0F, 1.2F, 0.0F).rotateX(1.57F), 0.0F, 0.5F * strength, 0x9CFFB8, 0.7F * strength);
    }

    /** Una bolla verde percorsa da quadranti di orologio che girano a scatti. */
    private static void timeField(MultiBufferSource buffers, Matrix4f matrix, EffectPacket packet, float age, float left) {
        float grow = 1.0F - (float) Math.pow(1.0F - Math.min(1.0F, age / 18.0F), 3.0);
        float alpha = Math.min(1.0F, left / 16.0F);
        float radius = packet.size() * grow;
        float tick = Mth.floor(age / 10.0F) + HeroMotion.smooth(Math.min(1.0F, (age % 10.0F) / 3.0F));
        Matrix4f floor = new Matrix4f(matrix).translate(0.0F, -0.93F, 0.0F);
        quad(buffers.getBuffer(CLOCK), floor, radius, -tick * 0.26F, packet.color(), 0.65F * alpha);
        quad(buffers.getBuffer(CLOCK), new Matrix4f(floor).translate(0.0F, 0.02F, 0.0F), radius * 0.55F, tick * 0.52F, 0xB8FFC8, 0.8F * alpha);
        quad(buffers.getBuffer(SEAL), new Matrix4f(floor).translate(0.0F, 0.04F, 0.0F), radius * 0.25F, -tick * 0.8F, packet.color(), 0.9F * alpha);
        VertexConsumer glow = buffers.getBuffer(EffectTypes.GLOW);
        for (int i = 0; i < 5; i++) {
            Matrix4f great = new Matrix4f(matrix).rotateY(age * 0.008F + i * 0.63F).rotateX(Mth.HALF_PI);
            EffectTypes.ring(glow, great, 0.0F, radius, 0.14F, packet.color(), 0.4F * alpha);
        }
        for (int i = 1; i < 4; i++) {
            float height = radius * i / 4.0F;
            EffectTypes.ring(glow, matrix, height, Mth.sqrt(radius * radius - height * height), 0.1F, packet.color(), 0.3F * alpha);
        }
        for (int i = 0; i < 3; i++) {
            Matrix4f dial = new Matrix4f(matrix).translate(0.0F, 2.6F + i * 1.5F, 0.0F).rotateZ(0.25F * Mth.sin(age * 0.03F + i));
            quad(buffers.getBuffer(CLOCK), dial, (4.2F - i) * grow, tick * 0.35F * (i % 2 == 0 ? 1 : -1), packet.color(), 0.6F * alpha);
        }
    }

    /** Le copie: lo stesso Strange, disegnato di nuovo tutt'attorno con le stesse mosse. */
    private static void clones(RenderLevelStageEvent event, Effect effect, MultiBufferSource buffers, Vec3 camera, float partialTick) {
        if (drawingClones || !(effect.level.getEntity(effect.packet.entityId()) instanceof AbstractClientPlayer player)) {
            return;
        }
        EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        int count = Math.round(effect.packet.size());
        float age = effect.age + partialTick;
        float spread = HeroMotion.smooth(Math.min(1.0F, Math.min(age / 12.0F, (effect.packet.duration() - age) / 10.0F)));
        PoseStack poseStack = event.getPoseStack();
        drawingClones = true;
        try {
            for (int i = 0; i < count; i++) {
                Vec3 spot = player.getPosition(partialTick).add(DoctorStrangeHero.cloneOffset(i, count, effect.level.getGameTime() + partialTick).scale(spread));
                poseStack.pushPose();
                poseStack.translate(spot.x - camera.x, spot.y - camera.y, spot.z - camera.z);
                int light = LevelRenderer.getLightColor(effect.level, BlockPos.containing(spot.add(0.0, 1.0, 0.0)));
                dispatcher.getRenderer(player).render(player, player.getViewYRot(partialTick), partialTick, poseStack, buffers, light);
                Matrix4f feet = new Matrix4f(poseStack.last().pose()).translate(0.0F, 0.04F, 0.0F);
                quad(buffers.getBuffer(SEAL), feet, 0.7F * spread, age * 0.08F, ORANGE, 0.8F);
                poseStack.popPose();
            }
        } finally {
            drawingClones = false;
        }
    }

    /** Fasce rosse che girano attorno alla vittima e si stringono, legate da tentacoli. */
    private static void bands(MultiBufferSource buffers, Matrix4f matrix, Entity entity, float age, float left) {
        if (entity == null) {
            return;
        }
        float squeeze = 1.0F - HeroMotion.smooth(Math.min(1.0F, age / 12.0F)) * 0.42F;
        float alpha = Math.min(1.0F, left / 10.0F);
        float radius = (entity.getBbWidth() * 0.75F + 0.3F) * (0.55F + squeeze);
        VertexConsumer veil = buffers.getBuffer(EffectTypes.VEIL);
        VertexConsumer glow = buffers.getBuffer(EffectTypes.GLOW);
        for (int i = 0; i < 5; i++) {
            Matrix4f band = new Matrix4f(matrix).translate(0.0F, entity.getBbHeight() * (0.15F + 0.18F * i), 0.0F)
                    .rotateY(age * 0.05F * (i % 2 == 0 ? 1 : -1)).rotateX(0.42F * Mth.sin(i * 1.9F + age * 0.04F)).rotateZ(0.35F * Mth.cos(i * 2.3F));
            hoop(veil, band, radius, 0.09F, 0xA80F1C, 0.95F * alpha);
            EffectTypes.ring(glow, band, 0.0F, radius * 1.01F, 0.07F, 0xFF4040, 0.75F * alpha);
        }
        EffectTypes.disc(glow, new Matrix4f(matrix).translate(0.0F, 0.05F, 0.0F), 0.0F, radius * 1.9F, 0xE01828, 0.5F * alpha);
    }

    /** Fascia verticale chiusa ad anello, larga {@code height}. */
    private static void hoop(VertexConsumer consumer, Matrix4f matrix, float radius, float height, int color, float alpha) {
        int sides = 20;
        for (int i = 0; i < sides; i++) {
            float from = Mth.TWO_PI * i / sides;
            float to = Mth.TWO_PI * (i + 1) / sides;
            EffectTypes.vertex(consumer, matrix, Mth.cos(from) * radius, -height, Mth.sin(from) * radius, color, alpha);
            EffectTypes.vertex(consumer, matrix, Mth.cos(to) * radius, -height, Mth.sin(to) * radius, color, alpha);
            EffectTypes.vertex(consumer, matrix, Mth.cos(to) * radius, height, Mth.sin(to) * radius, color, alpha);
            EffectTypes.vertex(consumer, matrix, Mth.cos(from) * radius, height, Mth.sin(from) * radius, color, alpha);
        }
    }

    // ------------------------------------------------------------ Spider-Man

    private static void cocoon(MultiBufferSource buffers, Matrix4f matrix, Entity entity, float left) {
        if (entity == null) {
            return;
        }
        VertexConsumer veil = buffers.getBuffer(EffectTypes.VEIL);
        float alpha = Math.min(1.0F, left / 8.0F);
        float radius = entity.getBbWidth() * 0.66F + 0.06F;
        for (int i = 0; i < 11; i++) {
            float height = entity.getBbHeight() * (0.06F + 0.085F * i);
            Matrix4f loop = new Matrix4f(matrix).translate(0.0F, height, 0.0F).rotateY(i * 1.7F)
                    .rotateX(0.38F * Mth.sin(i * 2.1F)).rotateZ(0.38F * Mth.cos(i * 1.3F));
            hoop(veil, loop, radius * (1.0F - 0.03F * (i % 3)), 0.016F + 0.012F * (i % 3), 0xF2F6FA, 0.92F * alpha);
        }
    }

    /** La granata di ragnatela: raggi e anelli che si aprono di scatto. */
    private static void net(MultiBufferSource buffers, Matrix4f matrix, float size, float age, float left) {
        VertexConsumer veil = buffers.getBuffer(EffectTypes.VEIL);
        float open = overshoot(Math.min(1.0F, age / 6.0F)) * size;
        float alpha = Math.min(1.0F, left / 12.0F);
        for (int spoke = 0; spoke < 14; spoke++) {
            float angle = Mth.TWO_PI * spoke / 14.0F;
            float next = Mth.TWO_PI * (spoke + 1) / 14.0F;
            Vec3 tip = new Vec3(Math.cos(angle) * open, 0.35 * Math.sin(spoke * 2.4), Math.sin(angle) * open);
            Vec3 nextTip = new Vec3(Math.cos(next) * open, 0.35 * Math.sin((spoke + 1) % 14 * 2.4), Math.sin(next) * open);
            thread(veil, matrix, Vec3.ZERO, tip, alpha);
            for (int ring = 1; ring <= 5; ring++) {
                thread(veil, matrix, tip.scale(ring / 5.0), nextTip.scale(ring / 5.0), alpha * 0.9F);
            }
        }
    }

    private static void thread(VertexConsumer consumer, Matrix4f matrix, Vec3 from, Vec3 to, float alpha) {
        thread(consumer, matrix, from, to, 0.022F, 0xF2F6FA, alpha);
    }

    /** Un filo: due strisce incrociate, visibili da ogni lato. */
    private static void thread(VertexConsumer consumer, Matrix4f matrix, Vec3 from, Vec3 to, float width, int color, float alpha) {
        for (int turn = 0; turn < 2; turn++) {
            float dy = turn == 0 ? width : 0.0F;
            float dx = turn == 0 ? 0.0F : width;
            EffectTypes.vertex(consumer, matrix, (float) from.x - dx, (float) from.y - dy, (float) from.z - dx, color, alpha);
            EffectTypes.vertex(consumer, matrix, (float) from.x + dx, (float) from.y + dy, (float) from.z + dx, color, alpha);
            EffectTypes.vertex(consumer, matrix, (float) to.x + dx, (float) to.y + dy, (float) to.z + dx, color, alpha);
            EffectTypes.vertex(consumer, matrix, (float) to.x - dx, (float) to.y - dy, (float) to.z - dx, color, alpha);
        }
    }

    /** Le onde a zig-zag attorno alla testa, come nei fumetti. */
    private static void spiderSense(MultiBufferSource buffers, Matrix4f matrix, Entity entity, float age, float left) {
        if (entity == null) {
            return;
        }
        VertexConsumer veil = buffers.getBuffer(EffectTypes.VEIL);
        Matrix4f head = new Matrix4f(matrix).translate(0.0F, entity.getBbHeight() * 0.92F, 0.0F);
        float alpha = Math.min(1.0F, left / 10.0F);
        for (int ray = 0; ray < 12; ray++) {
            float angle = Mth.TWO_PI * ray / 12.0F;
            float lift = 0.35F + 0.3F * (ray % 3);
            float previousRadius = 0.42F;
            float previousTwist = 0.0F;
            for (int step = 1; step <= 5; step++) {
                float radius = 0.42F + step * 0.11F * (0.8F + 0.2F * Mth.sin(age * 0.9F));
                float twist = (step % 2 == 0 ? 0.12F : -0.12F) * Mth.cos(age * 1.3F + ray);
                Vec3 from = new Vec3(Math.cos(angle + previousTwist) * previousRadius, lift * (previousRadius - 0.3F), Math.sin(angle + previousTwist) * previousRadius);
                Vec3 to = new Vec3(Math.cos(angle + twist) * radius, lift * (radius - 0.3F), Math.sin(angle + twist) * radius);
                thread(veil, head, from, to, 0.014F, ray % 2 == 0 ? 0xFFFFFF : 0xFF4A55, alpha);
                previousRadius = radius;
                previousTwist = twist;
            }
        }
    }

    // ------------------------------------------------------------ Hulk

    /** L'aria compressa: anelli che avanzano e si allargano uno dietro l'altro. */
    private static void shockRings(MultiBufferSource buffers, Matrix4f plane, EffectPacket packet, float age) {
        VertexConsumer veil = buffers.getBuffer(EffectTypes.VEIL);
        VertexConsumer glow = buffers.getBuffer(EffectTypes.GLOW);
        boolean vertical = Math.abs(packet.direction().y) > 0.9;
        for (int i = 0; i < 4; i++) {
            float progress = (age - i * 2.0F) / (packet.duration() - 6.0F);
            if (progress <= 0.0F || progress >= 1.0F) {
                continue;
            }
            float spread = 1.0F - (1.0F - progress) * (1.0F - progress);
            float along = vertical ? 0.1F * i : packet.size() * 1.9F * spread;
            float radius = packet.size() * (vertical ? spread : 0.25F + 0.75F * spread);
            float alpha = (1.0F - progress) * 0.7F;
            EffectTypes.ring(veil, plane, along, radius, radius * 0.16F, packet.color(), alpha);
            EffectTypes.ring(glow, plane, along, radius * 0.98F, radius * 0.05F, 0xFFFFFF, alpha * 0.6F);
        }
    }

    private static void rubble(RenderLevelStageEvent event, Effect effect, MultiBufferSource buffers, Vec3 camera, float partialTick) {
        float age = effect.age + partialTick;
        float shrink = Math.min(1.0F, (effect.packet.duration() - age) / 8.0F);
        BlockRenderDispatcher blocks = Minecraft.getInstance().getBlockRenderer();
        PoseStack poseStack = event.getPoseStack();
        for (Rubble piece : effect.rubble) {
            double height = piece.velocity.y * age - 0.022 * age * age;
            if (height < -1.0) {
                continue;
            }
            Vec3 spot = piece.start.add(piece.velocity.x * age, Math.max(-0.35, height), piece.velocity.z * age);
            poseStack.pushPose();
            poseStack.translate(spot.x - camera.x, spot.y - camera.y, spot.z - camera.z);
            poseStack.mulPose(new Quaternionf().rotateXYZ(piece.spin * age * 0.03F, piece.spin * age * 0.02F, piece.spin * age * 0.025F));
            float size = piece.size * shrink;
            poseStack.scale(size, size, size);
            poseStack.translate(-0.5F, -0.5F, -0.5F);
            blocks.renderSingleBlock(piece.state, poseStack, buffers, LevelRenderer.getLightColor(effect.level, BlockPos.containing(spot.add(0.0, 0.6, 0.0))),
                    OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            poseStack.popPose();
        }
    }
}
