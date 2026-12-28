package com.legacyheroes.mixin;

import com.legacyheroes.client.anim.HeroPose;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Unico punto in cui la mod entra nel codice di Minecraft: aggiunge le pose degli eroi al modello del giocatore. */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void legacyheroes$reset(LivingEntity entity, float limbSwing, float limbAmount, float age,
                                    float headYaw, float headPitch, CallbackInfo callback) {
        HeroPose.reset((PlayerModel<?>) (Object) this);
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void legacyheroes$pose(LivingEntity entity, float limbSwing, float limbAmount, float age,
                                   float headYaw, float headPitch, CallbackInfo callback) {
        HeroPose.apply((PlayerModel<?>) (Object) this, entity, limbSwing, limbAmount, age);
    }

    /** L'arma alzata al cielo prosegue la linea del braccio, invece di restare ad angolo retto. */
    @Inject(method = "translateToHand", at = @At("TAIL"))
    private void legacyheroes$aimWeapon(HumanoidArm arm, PoseStack poseStack, CallbackInfo callback) {
        HeroPose.aimWeapon(arm, poseStack);
    }
}
