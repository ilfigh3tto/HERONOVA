package com.legacyheroes.item;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.client.render.HeroSuitRenderer;
import com.legacyheroes.hero.Hero;
import com.legacyheroes.hero.HeroFlight;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.common.property.Properties;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/** Pezzo di costume con modello 3D modificabile in Blockbench (geo/item/armor). */
public class HeroSuitItem extends ArmorItem implements GeoItem {
    private static final RawAnimation VISOR_OPEN = RawAnimation.begin().thenPlayAndHold("visor.open");
    private static final RawAnimation VISOR_CLOSE = RawAnimation.begin().thenPlayAndHold("visor.close");
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("suit.idle");
    private static final RawAnimation MOVE = RawAnimation.begin().thenLoop("suit.move");
    private static final RawAnimation FLY = RawAnimation.begin().thenLoop("suit.fly");
    private static final double MOVING_THRESHOLD_SQR = 0.0025;

    private final Hero hero;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public HeroSuitItem(Hero hero, ArmorMaterial material, Type type, Properties properties) {
        super(material, type, properties);
        this.hero = hero;
    }

    public Hero getHero() {
        return hero;
    }

    /** Nome dei file geo e texture. */
    public String modelId() {
        return hero.id();
    }

    /** Nome del file di animazione, condiviso fra modelli simili. */
    public String animationId() {
        return hero.id();
    }

    /** Il costume è disegnato da GeckoLib; Forge chiede comunque una texture esistente. */
    @Override
    public String getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, String type) {
        return LegacyHeroes.MOD_ID + ":textures/item/armor/" + modelId() + ".png";
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.legacyheroes.full_suit").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private HeroSuitRenderer renderer;

            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack,
                                                          EquipmentSlot slot, HumanoidModel<?> original) {
                if (renderer == null) {
                    renderer = new HeroSuitRenderer(modelId(), animationId());
                }
                renderer.prepForRender(entity, stack, slot, original);
                return renderer;
            }
        });
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        if (getType() == Type.HELMET) {
            controllers.add(new AnimationController<>(this, "visor", 0, this::animateVisor));
        }
        if (getType() == Type.CHESTPLATE) {
            controllers.add(new AnimationController<>(this, "body", 8, this::animateBody));
        }
    }

    private PlayState animateVisor(AnimationState<HeroSuitItem> state) {
        ItemStack stack = state.getData(DataTickets.ITEMSTACK);
        boolean open = hasMovingVisor() && stack != null && SuitData.isVisorOpen(stack);
        return state.setAndContinue(open ? VISOR_OPEN : VISOR_CLOSE);
    }

    /** I caschi di naniti non hanno parti mobili: si sciolgono. */
    protected boolean hasMovingVisor() {
        return true;
    }

    private PlayState animateBody(AnimationState<HeroSuitItem> state) {
        Entity entity = state.getData(DataTickets.ENTITY);
        if (entity instanceof LivingEntity living && HeroFlight.isBoosting(living)) {
            return state.setAndContinue(FLY);
        }
        boolean moving = entity != null
                && entity.position().subtract(entity.xOld, entity.yOld, entity.zOld).horizontalDistanceSqr() > MOVING_THRESHOLD_SQR;
        return state.setAndContinue(moving ? MOVE : IDLE);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
