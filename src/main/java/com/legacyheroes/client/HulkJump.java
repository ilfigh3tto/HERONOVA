package com.legacyheroes.client;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.client.anim.HeroMotion;
import com.legacyheroes.hero.Hero;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.hero.HulkHero;
import com.legacyheroes.network.LeapPacket;
import com.legacyheroes.network.ModNetwork;
import com.legacyheroes.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Il salto di Hulk: più si tiene premuto lo spazio, più lontano atterra; in corsa ancora di più. */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class HulkJump {
    private static final int FULL_CHARGE = 32;
    /** Sotto questo tempo è un salto normale. */
    private static final int TAP = 4;
    private static int held;

    private HulkJump() {
    }

    /** Da 0 a 1; zero quando non si sta caricando. */
    public static float charge(float partialTick) {
        return held <= TAP ? 0.0F : Math.min(1.0F, (held - TAP + partialTick) / (FULL_CHARGE - TAP));
    }

    static void tick(LocalPlayer player, Hero hero) {
        boolean ready = hero == Heroes.HULK && HulkHero.growth(player) >= 100 && !player.getAbilities().flying && !player.isPassenger()
                && !player.isInWater() && Minecraft.getInstance().screen == null;
        if (!ready) {
            held = 0;
            return;
        }
        if (Minecraft.getInstance().options.keyJump.isDown() && (player.onGround() || held > 0)) {
            held++;
            return;
        }
        if (held == 0) {
            return;
        }
        float charge = charge(0.0F);
        held = 0;
        if (!player.onGround()) {
            return;
        }
        if (charge <= 0.0F) {
            player.jumpFromGround();
            return;
        }
        Vec3 look = Vec3.directionFromRotation(Math.min(player.getXRot(), 0.0F) * 0.5F, player.getYRot());
        double run = new Vec3(player.getX() - player.xo, 0.0, player.getZ() - player.zo).length();
        double forward = 0.35 + 2.0 * charge + (player.isSprinting() ? 0.8 : 0.0) * charge + run * 1.5;
        player.setDeltaMovement(look.x * forward, 0.62 + 1.25 * charge + Math.max(0.0, look.y) * 0.6 * charge, look.z * forward);
        player.setOnGround(false);
        ModNetwork.CHANNEL.sendToServer(new LeapPacket(charge));
    }

    /** Finché carica i piedi restano a terra: lo spazio non fa partire il salto di Minecraft. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onInput(MovementInputUpdateEvent event) {
        if (Heroes.HULK.isWornBy(event.getEntity()) && HulkHero.growth(event.getEntity()) >= 100 && !event.getEntity().getAbilities().flying
                && !event.getEntity().isInWater()) {
            event.getInput().jumping = false;
        }
    }

    /** I passi di un gigante: gli stessi suoni del terreno, ma gravi e pesanti. */
    @SubscribeEvent
    public static void onStep(PlayLevelSoundEvent.AtEntity event) {
        if (event.getEntity() instanceof Player player && event.getSound() != null && Heroes.HULK.isWornBy(player)
                && event.getSound().value().getLocation().getPath().endsWith(".step")) {
            float growth = HulkHero.growth(player) / 100.0F;
            event.setNewPitch(Mth.lerp(growth, event.getOriginalPitch(), 0.5F));
            event.setNewVolume(event.getOriginalVolume() + 0.6F * growth);
            if (player.level().isClientSide && growth >= 1.0F) {
                Vec3 feet = player.position();
                player.level().playLocalSound(feet.x, feet.y, feet.z, ModSounds.HEAVY_HIT.get(), SoundSource.PLAYERS, 0.32F, 0.55F, false);
                HeroMotion.of(player).stomp(player);
            }
        }
    }
}
