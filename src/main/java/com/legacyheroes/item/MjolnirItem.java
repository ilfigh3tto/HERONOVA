package com.legacyheroes.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import com.legacyheroes.entity.MjolnirEntity;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.property.Properties;

/** Arma uru di Thor che si lancia e torna in mano. */
public class MjolnirItem extends Item {
    private final Multimap<Attribute, AttributeModifier> attributes;
    private final float throwDamage;
    private final String tooltipKey;

    /** @param attackDamage danno in mischia oltre a quello della mano; @param attackSpeed variazione rispetto a 4 */
    public MjolnirItem(double attackDamage, double attackSpeed, float throwDamage, String tooltipKey, Properties properties) {
        super(properties);
        this.throwDamage = throwDamage;
        this.tooltipKey = tooltipKey;
        attributes = ImmutableMultimap.of(
                Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_UUID,
                        "Weapon modifier", attackDamage, AttributeModifier.Operation.ADDITION),
                Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_UUID,
                        "Weapon modifier", attackSpeed, AttributeModifier.Operation.ADDITION));
    }

    public float throwDamage() {
        return throwDamage;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer
                && stack.is(com.legacyheroes.registry.ModItems.MJOLNIR.get()) && !com.legacyheroes.hero.Worthiness.mayLift(serverPlayer)) {
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide) {
            int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().selected : Inventory.SLOT_OFFHAND;
            MjolnirEntity hammer = new MjolnirEntity(level, player, stack.copy(), slot);
            hammer.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, MjolnirEntity.THROW_SPEED, 0.0F);
            level.addFreshEntity(hammer);
            level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 1.0F, 0.7F);
        }
        player.setItemInHand(hand, ItemStack.EMPTY);
        return InteractionResultHolder.sidedSuccess(ItemStack.EMPTY, level.isClientSide);
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        target.knockback(1.0, attacker.getX() - target.getX(), attacker.getZ() - target.getZ());
        return true;
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(EquipmentSlot slot, ItemStack stack) {
        return slot == EquipmentSlot.MAINHAND ? attributes : super.getAttributeModifiers(slot, stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(tooltipKey).withStyle(ChatFormatting.GRAY));
    }
}
