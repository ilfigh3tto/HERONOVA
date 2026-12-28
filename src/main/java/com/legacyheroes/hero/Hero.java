package com.legacyheroes.hero;

import com.legacyheroes.item.HeroSuitItem;
import com.legacyheroes.network.HeroAnimationPacket;
import com.legacyheroes.network.ModNetwork;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

/**
 * Base di ogni supereroe. Per aggiungerne uno: estendi questa classe, registralo in {@link Heroes}
 * e crea i quattro pezzi del costume in ModItems. Le icone in basso a destra compaiono da sole.
 */
public abstract class Hero {
    public static final List<EquipmentSlot> SUIT_SLOTS =
            List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

    private final String id;

    /** @param id coincide con il nome dei file geo, texture e animazione in assets/legacyheroes */
    protected Hero(String id) {
        this.id = id;
    }

    public final String id() {
        return id;
    }

    /** Le abilità disponibili adesso; i tasti assenti non mostrano icone. */
    public abstract Map<AbilityKey, Ability> abilities(LivingEntity wearer);

    /** L'attacco leggero (R + sinistro) o pesante (R + destro); null se in questo momento manca. */
    public abstract Attack attack(LivingEntity wearer, boolean heavy);

    /** Quello che si sta caricando in quella fase; null se non c'è nulla da caricare. */
    public Attack attack(LivingEntity wearer, Combat.Phase phase) {
        return phase == Combat.Phase.CHEST ? null : attack(wearer, phase == Combat.Phase.HEAVY);
    }

    /** Un potere sul solo tasto destro del mouse, da mostrare fra le icone; null se non c'è. */
    public Ability mouseAbility() {
        return null;
    }

    /** Una ruota di poteri aperta da un tasto suo, da mostrare fra le icone; null se non c'è. */
    public Ability wheelAbility() {
        return null;
    }

    public abstract int hudColor(LivingEntity wearer);

    /** Dimensioni del corpo rispetto a una persona. */
    public float scale(LivingEntity wearer) {
        return 1.0F;
    }

    /** Riserva da mostrare come barra sopra i poteri, da 0 a 1; negativa se l'eroe non ne ha. */
    public float gauge(LivingEntity wearer) {
        return -1.0F;
    }

    /** Il danno in più dei pugni. */
    public void onMeleeHit(ServerPlayer player, LivingHurtEvent event) {
    }

    /** Rimette il costume con B; false se non è disponibile. */
    public boolean dressUp(ServerPlayer player) {
        return Costumes.wearFromInventory(player, this);
    }

    /** Toglie il costume con B. */
    public boolean undress(ServerPlayer player) {
        return Costumes.stow(player, this);
    }

    /** I poteri si attivano solo con il costume completo. */
    public boolean isWornBy(LivingEntity entity) {
        for (EquipmentSlot slot : SUIT_SLOTS) {
            if (!(entity.getItemBySlot(slot).getItem() instanceof HeroSuitItem suit) || suit.getHero() != this) {
                return false;
            }
        }
        return true;
    }

    public final boolean useAbility(ServerPlayer player, AbilityKey key) {
        Ability ability = abilities(player).get(key);
        if (ability == null || player.isSpectator() || !AbilityCooldowns.isReady(player, ability)) {
            return false;
        }
        if (!hasEnergy(player, ability.energyCost()) || !ability.action().test(player)) {
            return false;
        }
        spendEnergy(player, ability.energyCost());
        ModNetwork.sendToTracking(player, new HeroAnimationPacket(player.getId(), ability.id()));
        if (ability.cooldownTicks() > 0) {
            AbilityCooldowns.start(player, ability);
        }
        return true;
    }

    /** Gli eroi senza energia possono sempre usare i poteri. */
    public boolean hasEnergy(LivingEntity wearer, int amount) {
        return true;
    }

    protected void spendEnergy(ServerPlayer player, int amount) {
    }

    /** Chiamato ogni tick sul server mentre il costume completo è indossato. */
    public void serverTick(ServerPlayer player) {
    }

    /** Restituisce il danno che il giocatore subisce davvero; 0 lo annulla. */
    public float modifyDamage(Player player, DamageSource source, float amount) {
        return amount;
    }

    public abstract boolean canFly(Player player);

    /** Velocità in blocchi per tick durante il volo in scatto. */
    public abstract double boostSpeed(LivingEntity wearer);
}
