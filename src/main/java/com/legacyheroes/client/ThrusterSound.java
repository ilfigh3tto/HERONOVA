package com.legacyheroes.client;

import com.legacyheroes.client.anim.HeroMotion;
import com.legacyheroes.entity.SuitEntity;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.item.SuitData;
import com.legacyheroes.registry.ModSounds;
import com.legacyheroes.suit.BodyPart;
import com.legacyheroes.suit.SuitParts;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Il rombo dei propulsori. Per sé stessi esistono due versioni: quella ovattata che filtra dentro il casco chiuso
 * e quella piena che si sente a visiera aperta o in terza persona. Gli altri si sentono da fuori, più piano da lontano.
 */
public class ThrusterSound extends AbstractTickableSoundInstance {
    private static final Map<LivingEntity, ThrusterSound> OUTSIDE = new WeakHashMap<>();
    private static ThrusterSound inside;

    private final LivingEntity source;
    private final boolean muffled;

    private ThrusterSound(LivingEntity source, boolean muffled) {
        super(muffled ? ModSounds.THRUSTER_INSIDE.get() : ModSounds.THRUSTER.get(), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
        this.source = source;
        this.muffled = muffled;
        looping = true;
        delay = 0;
        volume = 0.01F;
        relative = muffled;
        attenuation = muffled ? Attenuation.NONE : Attenuation.LINEAR;
        follow();
    }

    /** Chiamato a ogni tick: accende il suono di chi ha appena acceso i propulsori. */
    static void update(ClientLevel level) {
        SoundManager sounds = Minecraft.getInstance().getSoundManager();
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || thrust(living) < 0.04F) {
                continue;
            }
            ThrusterSound current = OUTSIDE.get(living);
            if (current == null || current.isStopped() || !sounds.isActive(current)) {
                current = new ThrusterSound(living, false);
                OUTSIDE.put(living, current);
                sounds.play(current);
            }
            if (living == Minecraft.getInstance().player && (inside == null || inside.isStopped() || !sounds.isActive(inside))) {
                inside = new ThrusterSound(living, true);
                sounds.play(inside);
            }
        }
    }

    private static float thrust(LivingEntity entity) {
        if (entity instanceof SuitEntity suit) {
            return suit.isAirborne() ? 0.4F + (float) Math.min(0.6, suit.getDeltaMovement().length() * 0.7) : 0.0F;
        }
        return entity instanceof Player player && Heroes.wornBy(player) == Heroes.IRON_MAN ? HeroMotion.of(player).thrust(1.0F) : 0.0F;
    }

    private void follow() {
        x = source.getX();
        y = source.getY();
        z = source.getZ();
    }

    private static boolean isInsideHelmet(LivingEntity entity) {
        return entity == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson()
                && SuitParts.has(entity, BodyPart.HELMET) && !SuitData.isVisorOpen(entity.getItemBySlot(EquipmentSlot.HEAD));
    }

    @Override
    public void tick() {
        float thrust = thrust(source);
        if (source.isRemoved() || thrust < 0.02F && volume < 0.02F) {
            stop();
            return;
        }
        follow();
        float target;
        if (muffled) {
            target = isInsideHelmet(source) ? 0.42F * thrust : 0.0F;
        } else if (isInsideHelmet(source)) {
            target = 0.0F;
        } else {
            boolean ownEyes = source == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
            // A visiera aperta il rumore investe in pieno; da fuori, in terza persona, è forte ma più lontano
            target = (ownEyes ? 1.0F : 0.75F) * (0.35F + 0.65F * thrust) * Math.min(1.0F, thrust * 4.0F);
        }
        volume += (target - volume) * 0.25F;
        volume = Math.max(0.001F, volume);
        pitch = 0.82F + 0.42F * thrust + (muffled ? -0.08F : 0.0F);
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }
}
