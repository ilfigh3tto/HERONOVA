package com.legacyheroes.hero;

import com.legacyheroes.network.AimPacket;
import com.legacyheroes.network.HeroAnimationPacket;
import com.legacyheroes.network.ModNetwork;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/** La guardia di chi tiene premuto R: il server misura la carica, il client dice solo quali tasti sono giù. */
public final class Combat {
    /** CHEST è l'unibeam che si carica tenendo premuto il suo tasto, senza guardia. */
    public enum Phase {
        NONE, AIM, LIGHT, HEAVY, CHEST;

        public boolean isCharging() {
            return ordinal() >= LIGHT.ordinal();
        }
    }

    private record Stance(Phase phase, int since) {
    }

    private static final Map<UUID, Stance> STANCES = new HashMap<>();

    private Combat() {
    }

    public static Phase phase(ServerPlayer player) {
        Stance stance = STANCES.get(player.getUUID());
        return stance == null ? Phase.NONE : stance.phase();
    }

    public static void update(ServerPlayer player, Phase requested) {
        Hero hero = Heroes.wornBy(player);
        Stance old = STANCES.getOrDefault(player.getUUID(), new Stance(Phase.NONE, 0));
        Phase next = hero == null || player.isSpectator() || !player.isAlive() ? Phase.NONE : requested;
        if (next == old.phase()) {
            return;
        }
        // Il colpo parte lasciando il pulsante, e anche se R viene rilasciato un istante prima
        if (hero != null && player.isAlive() && !player.isSpectator() && old.phase().isCharging()) {
            Attack attack = hero.attack(player, old.phase());
            if (attack != null && !attack.isContinuous()) {
                fire(player, hero, attack, attack.charge(now(player) - old.since()));
            }
        }
        if (next.isCharging() && !canStart(player, hero, next)) {
            next = next == Phase.CHEST ? Phase.NONE : Phase.AIM;
        }
        set(player, next);
    }

    private static boolean canStart(ServerPlayer player, Hero hero, Phase phase) {
        Attack attack = hero.attack(player, phase);
        return attack != null && AbilityCooldowns.isReady(player, attack.ability())
                && hero.hasEnergy(player, attack.ability().energyCost());
    }

    private static int now(ServerPlayer player) {
        return player.server.getTickCount();
    }

    private static void set(ServerPlayer player, Phase phase) {
        if (phase == Phase.NONE) {
            STANCES.remove(player.getUUID());
        } else {
            STANCES.put(player.getUUID(), new Stance(phase, now(player)));
        }
        ModNetwork.sendToTracking(player, new AimPacket(player.getId(), phase));
    }

    public static boolean fire(ServerPlayer player, Hero hero, Attack attack, float charge) {
        Ability ability = attack.ability();
        if (!AbilityCooldowns.isReady(player, ability) || !hero.hasEnergy(player, ability.energyCost())
                || !attack.action().fire(player, charge)) {
            return false;
        }
        hero.spendEnergy(player, ability.energyCost());
        AbilityCooldowns.start(player, ability);
        ModNetwork.sendToTracking(player, new HeroAnimationPacket(player.getId(), ability.id()));
        return true;
    }

    static void tick(ServerPlayer player, Hero hero) {
        Stance stance = STANCES.get(player.getUUID());
        if (stance == null) {
            return;
        }
        if (hero == null) {
            set(player, Phase.NONE);
        } else if (stance.phase().isCharging()) {
            Attack attack = hero.attack(player, stance.phase());
            if (attack == null) {
                set(player, Phase.AIM);
            } else if (attack.isContinuous()) {
                fire(player, hero, attack, 0.0F);
            }
        }
    }

    static void forget(ServerPlayer player) {
        STANCES.remove(player.getUUID());
    }
}
