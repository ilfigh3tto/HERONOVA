package com.legacyheroes.item;

import com.legacyheroes.hero.Heroes;
import com.legacyheroes.network.ImplantsPacket;
import com.legacyheroes.network.ModNetwork;
import com.legacyheroes.suit.Hangar;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.property.Properties;

/** La prima dose cambia il sangue per sempre; dopo basta premere B per trasformarsi. */
public class GammaSerumItem extends Item {
    public GammaSerumItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer) {
            if (Heroes.wornBy(player) != null) {
                player.displayClientMessage(Component.translatable("message.legacyheroes.already_wearing"), true);
                return InteractionResultHolder.fail(stack);
            }
            Hangar.of(serverPlayer).exposeToGamma();
            ModNetwork.sendTo(serverPlayer, ImplantsPacket.of(serverPlayer));
            Heroes.HULK.dressUp(serverPlayer);
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.legacyheroes.gamma_serum").withStyle(ChatFormatting.GREEN));
    }
}
