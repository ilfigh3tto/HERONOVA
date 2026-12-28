package com.legacyheroes.item;

import com.legacyheroes.hero.Profile;
import com.legacyheroes.hero.Reactor;
import com.legacyheroes.network.EffectKind;
import com.legacyheroes.registry.ModItems;
import com.legacyheroes.registry.ModSounds;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.property.Properties;

/** Un reattore Arc da impiantare nel petto. Quello che c'era prima torna nello zaino. */
public class ReactorItem extends Item {
    private final Reactor reactor;

    public ReactorItem(Reactor reactor, Properties properties) {
        super(properties);
        this.reactor = reactor;
    }

    private static Item itemOf(Reactor reactor) {
        return switch (reactor) {
            case CAVE -> ModItems.CAVE_REACTOR.get();
            case PALLADIUM -> ModItems.MINI_ARC_REACTOR.get();
            case NEW_ELEMENT -> ModItems.NEW_ELEMENT_CORE.get();
            case NONE -> null;
        };
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer patient) {
            Profile profile = Profile.of(patient);
            Reactor previous = profile.reactor();
            if (previous == reactor) {
                player.displayClientMessage(Component.translatable("message.legacyheroes.reactor_present"), true);
                return InteractionResultHolder.fail(stack);
            }
            profile.setReactor(reactor);
            Profile.broadcast(patient);
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
                if (previous.isInstalled()) {
                    ItemStack old = new ItemStack(itemOf(previous));
                    if (!player.getInventory().add(old)) {
                        player.drop(old, false);
                    }
                }
            }
            if (!previous.isInstalled()) {
                player.hurt(level.damageSources().generic(), 3.0F);
            }
            EffectKind.REACTOR_IMPLANT.on(player, 1.0F, 50, 0x9FF2FF);
            level.playSound(null, player.blockPosition(), ModSounds.SUIT_ONLINE.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
            player.displayClientMessage(Component.translatable("message.legacyheroes.reactor_installed",
                    Component.translatable(reactor.translationKey()), Component.keybind("key.legacyheroes.ability_5")), false);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.legacyheroes.reactor").withStyle(ChatFormatting.GRAY));
        boolean cures = reactor == Reactor.NEW_ELEMENT;
        tooltip.add(Component.translatable(cures ? "tooltip.legacyheroes.reactor_cure" : "tooltip.legacyheroes.reactor_poison")
                .withStyle(cures ? ChatFormatting.AQUA : ChatFormatting.DARK_RED));
    }
}
