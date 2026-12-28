package com.legacyheroes.hero;

import java.util.Locale;

/** I reattori da impiantare nel petto, nell'ordine dei film. È il reattore a fare di qualcuno Iron Man. */
public enum Reactor {
    NONE(0.0F, 0.0F),
    /** Costruito in una grotta con dei rottami. */
    CAVE(1.6F, 1.0F),
    /** Quello rifinito in laboratorio: dura di più, ma il nucleo è sempre di palladio. */
    PALLADIUM(0.7F, 2.0F),
    /** Il nuovo elemento: non avvelena e guarisce chi era già malato. */
    NEW_ELEMENT(-60.0F, 5.0F);

    /** Quanto cresce l'avvelenamento, in punti percentuali al minuto. */
    public final float toxicityPerMinute;
    /** Quanto in fretta l'armatura si ricarica da sola. */
    public final float charge;

    Reactor(float toxicityPerMinute, float charge) {
        this.toxicityPerMinute = toxicityPerMinute;
        this.charge = charge;
    }

    public boolean isInstalled() {
        return this != NONE;
    }

    public String translationKey() {
        return "legacyheroes.reactor." + name().toLowerCase(Locale.ROOT);
    }
}
