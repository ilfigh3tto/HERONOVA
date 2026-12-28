package com.legacyheroes.hero;

import java.util.List;
import net.minecraft.world.entity.LivingEntity;

public final class Heroes {
    public static final IronManHero IRON_MAN = new IronManHero();
    public static final ThorHero THOR = new ThorHero();
    public static final SpiderManHero SPIDER_MAN = new SpiderManHero();
    public static final DoctorStrangeHero DOCTOR_STRANGE = new DoctorStrangeHero();
    public static final HulkHero HULK = new HulkHero();

    /** Aggiungi qui i prossimi eroi. */
    public static final List<Hero> ALL = List.of(IRON_MAN, THOR, SPIDER_MAN, DOCTOR_STRANGE, HULK);

    private Heroes() {
    }

    /** L'eroe di cui l'entità indossa il costume, oppure null. */
    public static Hero wornBy(LivingEntity entity) {
        for (Hero hero : ALL) {
            if (hero.isWornBy(entity)) {
                return hero;
            }
        }
        return null;
    }

    public static Hero byId(String id) {
        return ALL.stream().filter(hero -> hero.id().equals(id)).findFirst().orElse(null);
    }

    /** Dimensioni del corpo rispetto a una persona. */
    public static float scaleOf(LivingEntity entity) {
        Hero hero = wornBy(entity);
        return hero == null ? 1.0F : hero.scale(entity);
    }
}
