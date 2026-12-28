package com.legacyheroes.hero;

import com.legacyheroes.entity.BoulderEntity;
import com.legacyheroes.item.SuitData;
import com.legacyheroes.network.EffectKind;
import com.legacyheroes.registry.ModItems;
import com.legacyheroes.registry.ModSounds;
import com.legacyheroes.suit.Hangar;
import com.legacyheroes.util.BeamTrace;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

/**
 * Bruce Banner dopo il siero gamma. I quattro pezzi "hulk" sono il corpo trasformato: compaiono con la trasformazione,
 * non si possono togliere, e quando la rabbia finisce lasciano il posto all'armatura che si portava prima.
 */
public class HulkHero extends Hero {
    public static final int MAX_RAGE = 1_000;
    public static final int TRANSFORM_TICKS = 64;
    private static final int CALM_TICKS = 34;
    private static final float FULL_SCALE = 1.7F;
    private static final int GREEN = 0x5BFF3A;
    private static final int DUST = 0xCDBB95;
    private static final String BANNER = "legacyheroes_banner_armor";
    private static final String LEAPING = "legacyheroes_hulk_leap_power";
    private static final String LEAP_TICK = "legacyheroes_hulk_leap_tick";
    private static final String FURY_UNTIL = "legacyheroes_hulk_fury_until";

    private final Map<AbilityKey, Ability> abilities = new EnumMap<>(AbilityKey.class);
    private final Attack light = new Attack("hulk_punch", 9, 0, 25, this::punch);
    private final Attack heavy = new Attack("hulk_clap", 50, 0, 50, this::clap);

    public HulkHero() {
        super("hulk");
        abilities.put(AbilityKey.Z, new Ability("hulk_smash", 90, 0, player -> smash(player, 9.0, 24.0F)));
        abilities.put(AbilityKey.X, new Ability("boulder", 70, 0, this::throwBoulder));
        abilities.put(AbilityKey.C, new Ability("puny_god", 160, 0, PunyGod::start));
        abilities.put(AbilityKey.V, new Ability("roar", 240, 0, this::roar));
        abilities.put(AbilityKey.K, IronManAbilities.get("suit"));
        abilities.put(AbilityKey.N, new Ability("worldbreaker", 1_000, 0, this::worldbreaker));
    }

    /** Durante la trasformazione i poteri non rispondono. */
    @Override
    public Map<AbilityKey, Ability> abilities(LivingEntity wearer) {
        return growth(wearer) >= 100 ? Collections.unmodifiableMap(abilities) : Map.of();
    }

    @Override
    public Attack attack(LivingEntity wearer, boolean heavyAttack) {
        return growth(wearer) < 100 ? null : heavyAttack ? heavy : light;
    }

    @Override
    public int hudColor(LivingEntity wearer) {
        return 0x7CFF55;
    }

    @Override
    public float gauge(LivingEntity wearer) {
        return SuitData.getEnergyFraction(chest(wearer));
    }

    private static ItemStack chest(LivingEntity wearer) {
        return wearer.getItemBySlot(EquipmentSlot.CHEST);
    }

    /** Quanto è completa la trasformazione, da 0 a 100. */
    public static int growth(LivingEntity wearer) {
        return SuitData.getGrowth(chest(wearer));
    }

    @Override
    public float scale(LivingEntity wearer) {
        return 1.0F + (FULL_SCALE - 1.0F) * growth(wearer) / 100.0F;
    }

    // ------------------------------------------------------------ Trasformazione

    @Override
    public boolean dressUp(ServerPlayer player) {
        if (!Hangar.of(player).hasGamma() || isWornBy(player)) {
            return false;
        }
        ListTag banner = new ListTag();
        for (EquipmentSlot slot : SUIT_SLOTS) {
            CompoundTag entry = new CompoundTag();
            entry.putString("Slot", slot.getName());
            entry.put("Item", player.getItemBySlot(slot).save(new CompoundTag()));
            banner.add(entry);
        }
        player.getPersistentData().put(BANNER, banner);
        for (var piece : ModItems.hulkPieces()) {
            ItemStack stack = piece.get().getDefaultInstance();
            stack.enchant(Enchantments.BINDING_CURSE, 1);
            stack.getOrCreateTag().putInt("HideFlags", 3);
            player.setItemSlot(((ArmorItem) stack.getItem()).getEquipmentSlot(), stack);
        }
        SuitData.setEnergy(chest(player), MAX_RAGE);
        Hangar.of(player).rememberHero(this);
        Costumes.animate(player, "hulk_out");
        play(player, ModSounds.HULK_TRANSFORM.get(), 2.0F, 1.0F);
        return true;
    }

    @Override
    public boolean undress(ServerPlayer player) {
        if (SuitData.isShrinking(chest(player))) {
            return false;
        }
        SuitData.setShrinking(chest(player), true);
        Costumes.animate(player, "hulk_calm");
        play(player, SoundEvents.PLAYER_BREATH, 1.5F, 0.6F);
        return true;
    }

    public static void restoreBanner(ServerPlayer player) {
        for (EquipmentSlot slot : SUIT_SLOTS) {
            player.setItemSlot(slot, ItemStack.EMPTY);
        }
        for (Tag element : player.getPersistentData().getList(BANNER, Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            player.setItemSlot(EquipmentSlot.byName(entry.getString("Slot")), ItemStack.of(entry.getCompound("Item")));
        }
        player.getPersistentData().remove(BANNER);
    }

    /** Il corpo cresce a spasmi, non in modo uniforme. */
    private static int growthAt(float progress) {
        float spasm = progress + 0.055F * (float) Math.sin(progress * Math.PI * 8.0);
        return Math.round(100.0F * Math.max(0.0F, Math.min(1.0F, spasm)));
    }

    @Override
    public void serverTick(ServerPlayer player) {
        ItemStack chest = chest(player);
        int step = SuitData.getStep(chest);
        if (SuitData.isShrinking(chest)) {
            SuitData.setStep(chest, step - Math.max(1, TRANSFORM_TICKS / CALM_TICKS));
            SuitData.setGrowth(chest, growthAt((step - 1.0F) / TRANSFORM_TICKS));
            if (step <= 1) {
                restoreBanner(player);
            }
            return;
        }
        if (step < TRANSFORM_TICKS) {
            SuitData.setStep(chest, step + 1);
            SuitData.setGrowth(chest, step + 1 >= TRANSFORM_TICKS ? 100 : Math.min(99, growthAt((step + 1.0F) / TRANSFORM_TICKS)));
            transform(player, step);
            return;
        }
        boolean fury = player.level().getGameTime() < player.getPersistentData().getLong(FURY_UNTIL);
        if (player.tickCount % 20 == 0) {
            SpiderManHero.keep(player, MobEffects.REGENERATION, 1);
            SpiderManHero.keep(player, MobEffects.JUMP, 2);
            SpiderManHero.keep(player, MobEffects.MOVEMENT_SPEED, 1);
            if (!player.isCreative() && !fury) {
                addRage(player, -12);
                if (SuitData.getEnergy(chest) <= 0) {
                    undress(player);
                }
            }
        }
        if (fury && player.tickCount % 12 == 0 && player.onGround() && player.getDeltaMovement().horizontalDistanceSqr() > 0.001) {
            EffectKind.DEBRIS.send(player.serverLevel(), 0, player.position(), Vec3.ZERO, 2.0F, 16, DUST);
        }
        CompoundTag data = player.getPersistentData();
        if (data.contains(LEAPING)) {
            player.resetFallDistance();
            float power = data.getFloat(LEAPING);
            if (player.onGround() && player.tickCount - data.getInt(LEAP_TICK) > 6) {
                data.remove(LEAPING);
                smash(player, 3.5 + 5.0 * power, 8.0F + 14.0F * power);
                Costumes.animate(player, "hulk_smash");
            }
        }
        PunyGod.tick(player);
    }

    private void transform(ServerPlayer player, int step) {
        player.setDeltaMovement(0.0, Math.min(0.0, player.getDeltaMovement().y), 0.0);
        ServerLevel level = player.serverLevel();
        if (step % 16 == 8) {
            play(player, SoundEvents.RAVAGER_STEP, 1.5F, 0.5F);
            play(player, SoundEvents.WOOL_BREAK, 1.6F, 0.7F);
        }
        if (step == TRANSFORM_TICKS - 20) {
            // L'urlo finale spinge via tutto
            play(player, ModSounds.HULK_ROAR.get(), 3.0F, 1.0F);
            EffectKind.DEBRIS.send(level, 0, player.position(), Vec3.ZERO, 5.0F, 30, DUST);
            EffectKind.SHOCK_RINGS.send(level, 0, player.position().add(0.0, 0.3, 0.0), new Vec3(0.0, 1.0, 0.0), 6.0F, 18, GREEN);
            for (LivingEntity target : BeamTrace.livingAround(player, player.position(), 7.0)) {
                Vec3 away = target.position().subtract(player.position());
                target.knockback(2.0, -away.x, -away.z);
            }
        }
    }

    // ------------------------------------------------------------ Rabbia e danni

    private static void addRage(ServerPlayer player, int amount) {
        SuitData.setEnergy(chest(player), SuitData.getEnergy(chest(player)) + amount);
    }

    static boolean hurt(ServerPlayer player, LivingEntity target, float damage) {
        boolean fury = player.level().getGameTime() < player.getPersistentData().getLong(FURY_UNTIL);
        target.invulnerableTime = 0;
        boolean hit = target.hurt(player.damageSources().playerAttack(player), fury ? damage * 1.6F : damage);
        if (hit) {
            addRage(player, Math.round(damage * 2.0F));
        }
        return hit;
    }

    private static void play(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
        player.level().playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    @Override
    public float modifyDamage(Player player, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_FALL)) {
            return 0.0F;
        }
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return amount;
        }
        if (player instanceof ServerPlayer hulk) {
            addRage(hulk, Math.round(amount * 6.0F));
        }
        return amount * 0.35F;
    }

    /** Anche un pugno distratto di Hulk non è quello di una persona. */
    @Override
    public void onMeleeHit(ServerPlayer player, LivingHurtEvent event) {
        event.setAmount(Math.max(event.getAmount(), 9.0F));
    }

    // ------------------------------------------------------------ Mosse

    private boolean punch(ServerPlayer player, float charge) {
        Vec3 look = player.getLookAngle();
        List<LivingEntity> targets = BeamTrace.cast(player, 5.5, 1.3, true).targets();
        for (LivingEntity target : targets) {
            if (hurt(player, target, 14.0F * Attack.power(charge))) {
                target.knockback(2.0 + 2.0 * charge, -look.x, -look.z);
                target.setDeltaMovement(target.getDeltaMovement().add(0.0, 0.3 + 0.3 * charge, 0.0));
            }
        }
        Vec3 fist = player.getEyePosition().add(look.scale(2.6));
        if (!targets.isEmpty() || charge > 0.6F) {
            EffectKind.SHOCK_RINGS.send(player.serverLevel(), 0, fist, look, 1.4F + charge, 9, DUST);
        }
        play(player, targets.isEmpty() ? SoundEvents.PLAYER_ATTACK_SWEEP : ModSounds.HEAVY_HIT.get(), 1.4F, 0.7F + 0.2F * player.getRandom().nextFloat());
        return true;
    }

    /** Il battito di mani: un muro d'aria che travolge tutto ciò che c'è davanti. */
    private boolean clap(ServerPlayer player, float charge) {
        Vec3 look = player.getLookAngle();
        double range = 13.0 + 6.0 * charge;
        for (LivingEntity target : BeamTrace.livingAround(player, player.getEyePosition(), range)) {
            Vec3 toTarget = target.getBoundingBox().getCenter().subtract(player.getEyePosition());
            if (toTarget.normalize().dot(look) > 0.55 && hurt(player, target, 18.0F * Attack.power(charge))) {
                target.setDeltaMovement(look.scale(1.8 + charge).add(0.0, 0.5, 0.0));
                target.hurtMarked = true;
            }
        }
        Vec3 hands = player.getEyePosition().add(look.scale(2.2)).add(0.0, -0.4, 0.0);
        EffectKind.SHOCK_RINGS.send(player.serverLevel(), 0, hands, look, 5.0F + 3.0F * charge, 20, 0xE8F4E0);
        play(player, ModSounds.HULK_CLAP.get(), 3.0F, 1.0F - 0.2F * charge);
        return true;
    }

    private boolean smash(ServerPlayer player, double radius, float damage) {
        for (LivingEntity target : BeamTrace.livingAround(player, player.position(), radius)) {
            if (hurt(player, target, damage)) {
                Vec3 away = target.position().subtract(player.position()).normalize();
                target.setDeltaMovement(away.x * 0.9, 0.85, away.z * 0.9);
                target.hurtMarked = true;
            }
        }
        EffectKind.DEBRIS.send(player.serverLevel(), 0, player.position(), Vec3.ZERO, (float) radius * 0.75F, 34, DUST);
        EffectKind.SHOCK_RINGS.send(player.serverLevel(), 0, player.position().add(0.0, 0.2, 0.0), new Vec3(0.0, 1.0, 0.0), (float) radius, 16, DUST);
        play(player, ModSounds.HEAVY_HIT.get(), 2.5F, 0.5F);
        play(player, SoundEvents.GENERIC_EXPLODE, 1.2F, 0.7F);
        return true;
    }

    private boolean throwBoulder(ServerPlayer player) {
        BlockState ground = player.level().getBlockState(player.blockPosition().below());
        BoulderEntity.launch(player, ground.isAir() || ground.getRenderShape() != RenderShape.MODEL ? Blocks.STONE.defaultBlockState() : ground);
        EffectKind.DEBRIS.send(player.serverLevel(), 0, player.position().add(player.getLookAngle().multiply(1.5, 0.0, 1.5)), Vec3.ZERO, 1.6F, 22, DUST);
        play(player, SoundEvents.RAVAGER_ATTACK, 1.5F, 0.6F);
        return true;
    }

    /** Il salto lo decide il client di chi gioca: qui il terreno che cede e lo schianto quando ricade. */
    public void onLeap(ServerPlayer player, float charge) {
        player.getPersistentData().putFloat(LEAPING, charge);
        player.getPersistentData().putInt(LEAP_TICK, player.tickCount);
        EffectKind.DEBRIS.send(player.serverLevel(), 0, player.position(), Vec3.ZERO, 1.4F + 2.4F * charge, 26, DUST);
        play(player, ModSounds.HEAVY_HIT.get(), 1.2F + charge, 0.75F - 0.2F * charge);
        Costumes.animate(player, "super_leap");
    }

    private boolean roar(ServerPlayer player) {
        for (LivingEntity target : BeamTrace.livingAround(player, player.position(), 18.0)) {
            Vec3 away = target.position().subtract(player.position());
            target.knockback(1.6, -away.x, -away.z);
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 160, 2));
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 2));
        }
        EffectKind.SHOCK_RINGS.send(player.serverLevel(), 0, player.getEyePosition(), player.getLookAngle(), 8.0F, 24, GREEN);
        addRage(player, 150);
        play(player, ModSounds.HULK_ROAR.get(), 4.0F, 1.0F);
        return true;
    }

    private boolean worldbreaker(ServerPlayer player) {
        player.getPersistentData().putLong(FURY_UNTIL, player.level().getGameTime() + 360);
        SuitData.setEnergy(chest(player), MAX_RAGE);
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 360, 2, false, false));
        smash(player, 11.0, 28.0F);
        EffectKind.SHOCK_RINGS.send(player.serverLevel(), 0, player.position().add(0.0, 1.5, 0.0), new Vec3(0.0, 1.0, 0.0), 12.0F, 28, GREEN);
        play(player, ModSounds.HULK_ROAR.get(), 4.0F, 0.8F);
        return true;
    }

    @Override
    public boolean canFly(Player player) {
        return false;
    }

    @Override
    public double boostSpeed(LivingEntity wearer) {
        return 0.0;
    }
}
