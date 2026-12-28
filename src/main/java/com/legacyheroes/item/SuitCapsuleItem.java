package com.legacyheroes.item;

import com.legacyheroes.mark.Mark;
import com.legacyheroes.suit.SuitCommands;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.property.Properties;

/** Contenitore portatile di un'armatura: la valigetta della Mark V o il reattore a naniti delle Mark L e LXXXV. */
public class SuitCapsuleItem extends Item implements PoweredItem {
    private final Mark mark;

    public SuitCapsuleItem(Mark mark, Properties properties) {
        super(properties);
        this.mark = mark;
    }

    public Mark getMark() {
        return mark;
    }

    @Override
    public int energyCapacity() {
        return mark.capacity();
    }

    @Override
    public Component getName(ItemStack stack) {
        String kind = mark.assembly() == Mark.Assembly.NANO ? "nano" : "suitcase";
        return Component.translatable("item.legacyheroes.capsule." + kind, mark.displayName());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer) {
            SuitCommands.deployCapsule(serverPlayer, stack);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public ICapabilityProvider initCapabilities(ItemStack stack, CompoundTag nbt) {
        return new Battery(stack);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13.0F * SuitData.getEnergyFraction(stack));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x5FE3FF;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        MarkArmorItem.appendEnergy(stack, tooltip);
        MarkArmorItem.appendDeployment(mark, tooltip);
        tooltip.add(Component.translatable("tooltip.legacyheroes.capsule").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal(mark.film()).withStyle(ChatFormatting.DARK_GRAY));
    }
}
