package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.client.anim.AssemblyAnimations;
import com.legacyheroes.item.HeroSuitItem;
import com.legacyheroes.suit.BodyPart;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderArmEvent;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Minecraft non disegna l'armatura sul braccio in prima persona: qui si aggiunge il guanto del costume. */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class FirstPersonArmRenderer {
    private FirstPersonArmRenderer() {
    }

    @SubscribeEvent
    public static void onRenderArm(RenderArmEvent event) {
        AbstractClientPlayer player = event.getPlayer();
        ItemStack chestplate = player.getItemBySlot(EquipmentSlot.CHEST);
        if (!(chestplate.getItem() instanceof HeroSuitItem)
                || !(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) {
            return;
        }
        // Stessa posa neutra che vanilla usa per la mano
        PlayerModel<AbstractClientPlayer> model = renderer.getModel();
        model.attackTime = 0.0F;
        model.crouching = false;
        // Finché non ci si è mai visti da fuori il modello crede di essere un bambino, e il guanto verrebbe a metà
        model.young = false;
        model.swimAmount = 0.0F;
        model.setupAnim(player, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        model.rightArm.xRot = 0.0F;
        model.leftArm.xRot = 0.0F;

        HumanoidModel<?> armor = IClientItemExtensions.of(chestplate)
                .getHumanoidArmorModel(player, chestplate, EquipmentSlot.CHEST, model);
        if (armor instanceof HeroSuitRenderer suit) {
            BodyPart arm = event.getArm() == HumanoidArm.RIGHT ? BodyPart.RIGHT_ARM : BodyPart.LEFT_ARM;
            if (!AssemblyAnimations.isHidden(player, arm)) {
                suit.renderPart(event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(), arm, player, chestplate, model);
            }
        }
    }
}
