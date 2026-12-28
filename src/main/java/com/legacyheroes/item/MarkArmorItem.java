package com.legacyheroes.item;

import com.legacyheroes.hero.Heroes;
import com.legacyheroes.mark.Mark;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.property.Properties;

/** Un pezzo di una Mark. La corazza contiene il reattore, cioè la batteria di tutta l'armatura. */
public class MarkArmorItem extends HeroSuitItem implements PoweredItem {
    private final Mark mark;

    public MarkArmorItem(Mark mark, Type type, Properties properties) {
        super(Heroes.IRON_MAN, new MarkMaterial(mark), type, properties);
        this.mark = mark;
    }

    public Mark getMark() {
        return mark;
    }

    @Override
    public String modelId() {
        return mark.modelId();
    }

    @Override
    public int energyCapacity() {
        return getType() == Type.CHESTPLATE ? mark.capacity() : 0;
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable("item.legacyheroes.mark." + getType().getName(), mark.displayName());
    }

    /** Solo la Mark I si mette a mano: le altre richiedono la propria tecnologia. */
    @Override
    public boolean canEquip(ItemStack stack, EquipmentSlot slot, Entity entity) {
        return super.canEquip(stack, slot, entity) && (!(entity instanceof Player player) || canWearByHand(player));
    }

    private boolean canWearByHand(Player player) {
        return mark.assembly() == Mark.Assembly.MANUAL || player.isCreative();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (!canWearByHand(player)) {
            player.displayClientMessage(Component.translatable("message.legacyheroes.needs_gantry"), true);
            return InteractionResultHolder.fail(player.getItemInHand(hand));
        }
        return super.use(level, player, hand);
    }

    @Override
    public ICapabilityProvider initCapabilities(ItemStack stack, CompoundTag nbt) {
        return energyCapacity() > 0 ? new Battery(stack) : null;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return energyCapacity() > 0;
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
        appendEnergy(stack, tooltip);
        appendDeployment(mark, tooltip);
        tooltip.add(Component.literal(mark.film()).withStyle(ChatFormatting.DARK_GRAY));
    }

    /** Come arriva addosso l'armatura, e cosa serve perché arrivi. */
    static void appendDeployment(Mark mark, List<Component> tooltip) {
        String key = "legacyheroes.assembly." + mark.assembly().name().toLowerCase(Locale.ROOT);
        tooltip.add(Component.translatable("tooltip.legacyheroes.deployment",
                Component.translatable(key).withStyle(ChatFormatting.GOLD)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(key + ".hint").withStyle(ChatFormatting.DARK_GRAY));
    }

    static void appendEnergy(ItemStack stack, List<Component> tooltip) {
        if (SuitData.getCapacity(stack) > 0) {
            tooltip.add(Component.translatable("tooltip.legacyheroes.energy",
                    String.format("%,d", SuitData.getEnergy(stack)),
                    String.format("%,d", SuitData.getCapacity(stack))).withStyle(ChatFormatting.AQUA));
        }
    }
}
