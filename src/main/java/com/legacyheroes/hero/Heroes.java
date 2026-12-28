package com.legacyheroes.hero;

import java.util.List;
import net.minecraft.world.entity.LivingEntity;

public final class Heroes {
    public static final IronManHero IRON_MAN = new IronManHero();
    public static final ThorHero THOR = new ThorHero();

    /** Aggiungi qui i prossimi eroi. */
    public static final List<Hero> ALL = List.of(IRON_MAN, THOR);

    private Heroes() {
    }

    /** L'eroe di cui l'entità indossa il costume completo, oppure null. */
    public static Hero wornBy(LivingEntity entity) {
        for (Hero hero : ALL) {
            if (hero.isWornBy(entity)) {
                return hero;
            }
        }
        return null;
    }
}
