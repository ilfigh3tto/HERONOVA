package com.legacyheroes.item;

import com.legacyheroes.network.ImplantsPacket;
import com.legacyheroes.network.ModNetwork;
import com.legacyheroes.suit.Hangar;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.property.Properties;

/** Microchip iniettati nelle braccia: da quel momento le armature rispondono al richiamo ovunque, per sempre. */
public class ImplantsItem extends Item {
    private static final float INJECTION_DAMAGE = 4.0F;

    public ImplantsItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer) {
            Hangar.Bay bay = Hangar.of(serverPlayer);
            if (bay.hasImplants()) {
                player.displayClientMessage(Component.translatable("message.legacyheroes.implants_present"), true);
                return InteractionResultHolder.fail(stack);
            }
            bay.installImplants();
            ModNetwork.sendTo(serverPlayer, ImplantsPacket.of(serverPlayer));
            player.hurt(level.damageSources().generic(), INJECTION_DAMAGE);
            level.playSound(null, player.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.0F, 1.6F);
            player.displayClientMessage(Component.translatable("message.legacyheroes.implants_installed"), false);
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.legacyheroes.implants").withStyle(ChatFormatting.GRAY));
    }
}
