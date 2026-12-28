package com.legacyheroes.hero;

import com.legacyheroes.item.SuitData;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.suit.Hangar;
import com.legacyheroes.suit.SuitPieces;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Tutte le Mark: poteri, energia e caratteristiche dipendono dall'armatura indossata. */
public class IronManHero extends Hero {
    private static final int HOVER_COST_PER_TICK = 100;
    private static final int BOOST_COST_PER_TICK = 300;
    private static final int CLOAK_COST_PER_TICK = 200;
    private static final int PASSIVE_CHARGE_PER_TICK = 20;
    private static final int REPAIR_COST = 5_000;
    private static final int COST_PER_ABSORBED_DAMAGE = 1_000;
    private static final float ABSORBED_FRACTION = 0.4F;
    private static final float HEAVY_ABSORBED_FRACTION = 0.65F;
    private static final float SHIELD_ABSORBED_FRACTION = 0.9F;
    private static final double FREEZING_HEIGHT = 200.0;
    private static final double THAWING_HEIGHT = 140.0;
    private static final int FIRST_SEALED_MARK = 3;
    /** L'energia si aggiorna a blocchi, per non inviare pacchetti a ogni tick. */
    private static final int ENERGY_INTERVAL = 10;

    private final Map<Integer, Map<AbilityKey, Ability>> abilitiesByMark = new HashMap<>();

    public IronManHero() {
        super("iron_man");
    }

    private static ItemStack chestplate(LivingEntity entity) {
        return entity.getItemBySlot(EquipmentSlot.CHEST);
    }

    @Override
    public boolean isWornBy(LivingEntity entity) {
        return SuitPieces.completeMark(entity) != null;
    }

    @Override
    public Map<AbilityKey, Ability> abilities(LivingEntity wearer) {
        Mark mark = SuitPieces.completeMark(wearer);
        return mark == null ? Map.of() : abilitiesByMark.computeIfAbsent(mark.number(), number -> {
            Map<AbilityKey, Ability> abilities = new EnumMap<>(AbilityKey.class);
            mark.abilities().forEach((key, id) -> abilities.put(key, IronManAbilities.get(id)));
            return Collections.unmodifiableMap(abilities);
        });
    }

    @Override
    public int hudColor(LivingEntity wearer) {
        Mark mark = SuitPieces.completeMark(wearer);
        return mark != null && mark.ai().equals("friday") ? 0x7FD0FF : 0x5FE3FF;
    }

    @Override
    public boolean hasEnergy(LivingEntity wearer, int amount) {
        boolean creative = wearer instanceof Player player && player.isCreative();
        return creative || SuitData.getEnergy(chestplate(wearer)) >= amount;
    }

    @Override
    protected void spendEnergy(ServerPlayer player, int amount) {
        if (!player.isCreative()) {
            SuitData.consumeEnergy(chestplate(player), amount);
        }
    }

    // ------------------------------------------------------------ Ogni tick

    @Override
    public void serverTick(ServerPlayer player) {
        Mark mark = SuitPieces.completeMark(player);
        ItemStack chestplate = chestplate(player);
        updateShield(player, chestplate);
        updateIcing(player, mark, chestplate);
        if (player.tickCount % ENERGY_INTERVAL != 0) {
            return;
        }
        Hangar.of(player).markBuilt(mark.number());
        Hangar.of(player).setSelected(mark.number());
        updateEnergy(player, mark, chestplate);
        if (SuitData.getEnergy(chestplate) > 0) {
            applyLifeSupport(player, mark);
        } else {
            SuitData.setCloaked(chestplate, false);
        }
        if (SuitData.isCloaked(chestplate)) {
            keepEffect(player, MobEffects.INVISIBILITY);
        }
    }

    private static void updateEnergy(ServerPlayer player, Mark mark, ItemStack chestplate) {
        int change = PASSIVE_CHARGE_PER_TICK;
        if (!player.isCreative()) {
            if (HeroFlight.isFlying(player)) {
                int cost = player.isSprinting() ? BOOST_COST_PER_TICK : HOVER_COST_PER_TICK;
                change -= Math.round(cost * mark.scale() * (mark.has(Mark.Trait.EFFICIENT) ? 0.5F : 1.0F));
            }
            if (SuitData.isCloaked(chestplate)) {
                change -= CLOAK_COST_PER_TICK;
            }
        }
        SuitData.setEnergy(chestplate, SuitData.getEnergy(chestplate) + change * ENERGY_INTERVAL);
    }

    private static void applyLifeSupport(ServerPlayer player, Mark mark) {
        if (mark.number() >= FIRST_SEALED_MARK) {
            player.setAirSupply(player.getMaxAirSupply());
            player.setTicksFrozen(0);
        }
        if (mark.has(Mark.Trait.FIREPROOF)) {
            keepEffect(player, MobEffects.FIRE_RESISTANCE);
        }
        if (mark.has(Mark.Trait.RADIATION)) {
            player.removeEffect(MobEffects.POISON);
            player.removeEffect(MobEffects.WITHER);
        }
        if (mark.has(Mark.Trait.DEEP_SEA) && player.isUnderWater()) {
            keepEffect(player, MobEffects.NIGHT_VISION);
            keepEffect(player, MobEffects.DOLPHINS_GRACE);
        }
        boolean repairTick = player.tickCount % (ENERGY_INTERVAL * 4) == 0;
        if (mark.has(Mark.Trait.SELF_REPAIR) && repairTick && player.getHealth() < player.getMaxHealth()
                && SuitData.consumeEnergy(player.getItemBySlot(EquipmentSlot.CHEST), REPAIR_COST)) {
            player.heal(1.0F);
        }
    }

    private static void keepEffect(ServerPlayer player, MobEffect effect) {
        MobEffectInstance current = player.getEffect(effect);
        if (current == null || current.getDuration() < 220) {
            player.addEffect(new MobEffectInstance(effect, 240, 0, false, false, false));
        }
    }

    private static void updateShield(ServerPlayer player, ItemStack chestplate) {
        if (!SuitData.isShielded(chestplate)) {
            return;
        }
        if (player.level().getGameTime() >= player.getPersistentData().getLong(IronManAbilities.SHIELD_UNTIL)) {
            SuitData.setShielded(chestplate, false);
            return;
        }
        if (player.tickCount % 2 == 0) {
            // Parete di scintille davanti al giocatore
            Vec3 center = player.getEyePosition().add(player.getLookAngle().scale(1.4)).add(0.0, -0.4, 0.0);
            player.serverLevel().sendParticles(ParticleTypes.END_ROD, center.x, center.y, center.z, 3, 0.5, 0.6, 0.5, 0.0);
        }
    }

    /** Il difetto della Mark II: ad alta quota il ghiaccio la spegne, come nel primo volo del film. */
    private static void updateIcing(ServerPlayer player, Mark mark, ItemStack chestplate) {
        if (!mark.has(Mark.Trait.ICING)) {
            return;
        }
        boolean frozen = SuitData.isFrozen(chestplate);
        if (!frozen && player.getY() > FREEZING_HEIGHT) {
            SuitData.setFrozen(chestplate, true);
            player.displayClientMessage(Component.translatable("message.legacyheroes.frozen"), true);
        } else if (frozen && player.getY() < THAWING_HEIGHT) {
            SuitData.setFrozen(chestplate, false);
            player.displayClientMessage(Component.translatable("message.legacyheroes.thawed"), true);
        }
        if (frozen && player.tickCount % 4 == 0) {
            player.serverLevel().sendParticles(ParticleTypes.SNOWFLAKE, player.getX(), player.getY(0.5), player.getZ(),
                    8, 0.4, 0.8, 0.4, 0.0);
        }
    }

    // ------------------------------------------------------------ Danni e volo

    @Override
    public float modifyDamage(Player player, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return amount;
        }
        ItemStack chestplate = chestplate(player);
        if (source.is(DamageTypeTags.IS_FALL)) {
            return SuitData.getEnergy(chestplate) > 0 ? 0.0F : amount;
        }
        Mark mark = SuitPieces.completeMark(player);
        float fraction = mark != null && mark.has(Mark.Trait.HEAVY) ? HEAVY_ABSORBED_FRACTION : ABSORBED_FRACTION;
        if (SuitData.isShielded(chestplate)) {
            fraction = SHIELD_ABSORBED_FRACTION;
        }
        float absorbed = amount * fraction;
        int cost = Math.round(absorbed * COST_PER_ABSORBED_DAMAGE);
        return player.isCreative() || SuitData.consumeEnergy(chestplate, cost) ? amount - absorbed : amount;
    }

    @Override
    public boolean canFly(Player player) {
        Mark mark = SuitPieces.completeMark(player);
        ItemStack chestplate = chestplate(player);
        return mark != null && !mark.has(Mark.Trait.NO_FLIGHT) && !SuitData.isFrozen(chestplate)
                && SuitData.getEnergy(chestplate) > 0;
    }

    @Override
    public double boostSpeed(LivingEntity wearer) {
        Mark mark = SuitPieces.completeMark(wearer);
        return mark == null ? 1.0 : mark.boost();
    }

    /** Dimensioni del corpo: le Hulkbuster sono molto più grandi di una persona. */
    public static float scaleOf(LivingEntity entity) {
        Mark mark = SuitPieces.completeMark(entity);
        return mark == null ? 1.0F : mark.scale();
    }
}
