package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.client.anim.HeroMotion;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/** Crepe disegnate sopra il terreno, che svaniscono da sole: i blocchi non vengono toccati. */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class CrackRenderer {
    private static final ResourceLocation CRACKS = LegacyHeroes.id("textures/effect/cracks.png");
    private static final int LIFETIME = 170;
    private static final int FADE = 45;
    private static final int GLOW_TICKS = 40;
    private static final int LIMIT = 24;

    private record Tile(BlockPos pos, float y) {
    }

    private static final class Crack {
        private final Vec3 center;
        private final float radius;
        private final float turn;
        private final int glow;
        private final List<Tile> tiles = new ArrayList<>();
        private int age;

        private Crack(Vec3 center, float radius, float turn, int glow) {
            this.center = center;
            this.radius = radius;
            this.turn = turn;
            this.glow = glow;
        }
    }

    private static final Deque<Crack> CRACKS_LIST = new ArrayDeque<>();

    private CrackRenderer() {
    }

    /** @param glow colore delle crepe finché sono calde, o 0 se non brillano */
    public static void add(Level level, Vec3 center, float radius, int glow) {
        Crack crack = new Crack(center, radius, level.random.nextFloat() * Mth.TWO_PI, glow);
        int reach = Mth.ceil(radius);
        for (int x = -reach; x <= reach; x++) {
            for (int z = -reach; z <= reach; z++) {
                BlockPos column = BlockPos.containing(center.x + x, center.y, center.z + z);
                for (int drop = 1; drop >= -2; drop--) {
                    BlockPos pos = column.above(drop);
                    BlockState state = level.getBlockState(pos);
                    boolean open = level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty();
                    var shape = state.getCollisionShape(level, pos);
                    if (!shape.isEmpty() && open) {
                        crack.tiles.add(new Tile(pos, pos.getY() + (float) shape.max(Direction.Axis.Y) + 0.012F));
                        break;
                    }
                }
            }
        }
        CRACKS_LIST.addLast(crack);
        if (CRACKS_LIST.size() > LIMIT) {
            CRACKS_LIST.removeFirst();
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (Minecraft.getInstance().level == null) {
            CRACKS_LIST.clear();
        } else if (!Minecraft.getInstance().isPaused()) {
            CRACKS_LIST.removeIf(crack -> ++crack.age >= LIFETIME);
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || CRACKS_LIST.isEmpty()) {
            return;
        }
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        Vec3 camera = event.getCamera().getPosition();
        Matrix4f view = event.getPoseStack().last().pose();
        for (Crack crack : CRACKS_LIST) {
            float age = crack.age + event.getPartialTick();
            float alpha = Math.min(1.0F, (LIFETIME - age) / FADE);
            // Le crepe corrono verso l'esterno nei primi istanti
            float grow = 0.35F + 0.65F * HeroMotion.smooth(Math.min(1.0F, age / 5.0F));
            draw(crack, EffectTypes.decal(buffers, CRACKS), view, camera, grow, 0xFFFFFF, 0.92F * alpha);
            if (crack.glow != 0 && age < GLOW_TICKS) {
                draw(crack, EffectTypes.sheet(buffers, CRACKS), view, camera, grow, crack.glow, 1.0F - age / GLOW_TICKS);
            }
        }
        buffers.endBatch(EffectTypes.decalType(CRACKS));
        buffers.endBatch(EffectTypes.sheetType(CRACKS));
    }

    private static void draw(Crack crack, VertexConsumer consumer, Matrix4f view, Vec3 camera, float grow, int color, float alpha) {
        float reach = crack.radius * grow;
        for (Tile tile : crack.tiles) {
            for (int corner = 0; corner < 4; corner++) {
                double x = tile.pos().getX() + (corner == 2 || corner == 3 ? 1 : 0);
                double z = tile.pos().getZ() + (corner == 1 || corner == 2 ? 1 : 0);
                float dx = (float) (x - crack.center.x) / reach;
                float dz = (float) (z - crack.center.z) / reach;
                float u = 0.5F + 0.5F * (dx * Mth.cos(crack.turn) - dz * Mth.sin(crack.turn));
                float v = 0.5F + 0.5F * (dx * Mth.sin(crack.turn) + dz * Mth.cos(crack.turn));
                EffectTypes.vertex(consumer, view, (float) (x - camera.x), (float) (tile.y() - camera.y), (float) (z - camera.z), color, alpha, u, v);
            }
        }
    }
}
