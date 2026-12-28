package com.legacyheroes.hero;

import net.minecraft.server.level.ServerPlayer;

/**
 * Attacco con il mouse, tenendo premuto R. Si carica finché si tiene il pulsante e parte quando lo si lascia.
 *
 * @param maxCharge tick per la carica massima; 0 = arma continua, che spara finché si tiene premuto
 */
public record Attack(Ability ability, int maxCharge, Action action) {
    /** Quanto fa più male un colpo caricato al massimo. */
    private static final float MAX_BONUS = 0.5F;

    @FunctionalInterface
    public interface Action {
        /** @param charge da 0 (colpo secco) a 1 (carica massima) */
        boolean fire(ServerPlayer player, float charge);
    }

    public Attack(String id, int cooldownTicks, int energyCost, int maxCharge, Action action) {
        this(new Ability(id, cooldownTicks, energyCost, player -> true), maxCharge, action);
    }

    public boolean isContinuous() {
        return maxCharge == 0;
    }

    public float charge(float ticks) {
        return isContinuous() ? 0.0F : Math.min(1.0F, ticks / maxCharge);
    }

    public static float power(float charge) {
        return 1.0F + MAX_BONUS * charge;
    }
}
