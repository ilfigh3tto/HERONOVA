package com.legacyheroes.hero;

import java.util.Locale;

/**
 * Gli incantesimi della ruota. Ognuno si lancia con una sequenza di tasti di movimento.
 *
 * @see Spells per quello che fanno
 */
public enum Spell {
    /** Fulmine viola che attraversa tutto. */
    BALTHAKK("WWSW", 160, 0xC25CFF, "eldritch_blast"),
    /** Fruste di fuoco che girano attorno a chi le evoca. */
    FLAME_WHIPS("ADADW", 260, 0xFF7A1E, "cyttorak"),
    /** Tutto ciò che vola contro diventa farfalle. */
    BUTTERFLIES("ASSDW", 300, 0x5AB8FF, "ikonn"),
    /** Una tromba d'aria che avanza e solleva. */
    WATOOMB("DSAWD", 280, 0xCFE8F2, "eldritch_blast"),
    /** Pioggia di fuoco da un cerchio in cielo. */
    FALTINE("SSADWW", 460, 0xFF4A1E, "time_stone"),
    /** Schegge di specchio che rimandano indietro i colpi. */
    MIRROR("SAWD", 420, 0xBFE8FF, "seraphim_shield"),
    /** Un passo solo, fin dove arriva lo sguardo. */
    ASTRAL_STEP("WSWD", 120, 0xFFC860, "portal"),
    /** Nebbia che nasconde chi la evoca. */
    MUNNOPOR("SASD", 500, 0x9C8CFF, "ikonn");

    /** Tempo per completare la sequenza. */
    public static final int TIME_LIMIT = 120;

    private final String combination;
    private final int color;
    private final String pose;
    private final Ability ability;

    Spell(String combination, int cooldownTicks, int color, String pose) {
        this.combination = combination;
        this.color = color;
        this.pose = pose;
        this.ability = new Ability("spell_" + name().toLowerCase(Locale.ROOT), cooldownTicks, 0, player -> false);
    }

    /** Lettere fra W, A, S, D: avanti, sinistra, indietro, destra. */
    public String combination() {
        return combination;
    }

    public int color() {
        return color;
    }

    /** La posa del corpo mentre lo lancia. */
    public String pose() {
        return pose;
    }

    /** Nome, icona e ricarica. */
    public Ability ability() {
        return ability;
    }
}
