package com.legacyheroes.hero;

import com.legacyheroes.LegacyHeroes;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Le zone in cui la Gemma del Tempo ha fermato tutto. Server e client tengono ciascuno la propria lista. */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID)
public final class TimeField {
    private record Field(Level level, Vec3 center, double radius, long until) {
        private boolean contains(Entity entity) {
            return entity.level() == level && entity.position().distanceTo(center) <= radius;
        }
    }

    private static final List<Field> FIELDS = new CopyOnWriteArrayList<>();
    private static final Map<Projectile, Vec3> FROZEN_PROJECTILES = new WeakHashMap<>();

    private TimeField() {
    }

    public static void add(Level level, Vec3 center, double radius, int duration) {
        FIELDS.add(new Field(level, center, radius, level.getGameTime() + duration));
    }

    public static boolean isFrozen(Entity entity) {
        for (Field field : FIELDS) {
            if (field.contains(entity)) {
                return true;
            }
        }
        return false;
    }

    /** I giocatori restano liberi: fermarli toglierebbe loro il controllo del gioco. */
    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (!FIELDS.isEmpty() && !(entity instanceof Player) && !(entity instanceof OwnableEntity) && isFrozen(entity)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.START || FIELDS.isEmpty()) {
            return;
        }
        Level level = event.level;
        for (Field field : FIELDS) {
            if (field.level() != level) {
                continue;
            }
            if (level.getGameTime() >= field.until()) {
                FIELDS.remove(field);
                releaseProjectiles(level);
                continue;
            }
            for (Projectile projectile : level.getEntitiesOfClass(Projectile.class, AABB.ofSize(field.center(),
                    field.radius() * 2.0, field.radius() * 2.0, field.radius() * 2.0), field::contains)) {
                FROZEN_PROJECTILES.putIfAbsent(projectile, projectile.getDeltaMovement());
                projectile.setNoGravity(true);
                projectile.setDeltaMovement(Vec3.ZERO);
            }
        }
    }

    private static void releaseProjectiles(Level level) {
        FROZEN_PROJECTILES.entrySet().removeIf(entry -> {
            if (entry.getKey().level() != level) {
                return false;
            }
            entry.getKey().setNoGravity(false);
            entry.getKey().setDeltaMovement(entry.getValue());
            return true;
        });
    }

    /** Uscendo dal mondo si dimentica tutto. */
    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        FIELDS.removeIf(field -> field.level() == event.getLevel());
    }
}
