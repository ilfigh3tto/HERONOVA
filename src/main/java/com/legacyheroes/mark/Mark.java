package com.legacyheroes.mark;

import com.legacyheroes.hero.AbilityKey;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Un'armatura di Iron Man. Tutti i valori arrivano da resources/legacyheroes/marks.json. */
public record Mark(int number, String name, String film, Assembly assembly, int tier, int requires,
                   int capacity, double boost, float power, int defense, float scale, String ai,
                   Set<Trait> traits, String light, String heavy,
                   Map<AbilityKey, String> abilities, int primaryColor, int secondaryColor) {

    /** Come si indossa l'armatura. */
    public enum Assembly {
        /** Pezzi fissati a mano, come nella grotta. */
        MANUAL,
        /** Bracci robotici della piattaforma. */
        GANTRY,
        /** Valigetta che si apre sul corpo. */
        SUITCASE,
        /** Capsula che insegue i bracciali. */
        BRACELETS,
        /** Pezzi autonomi richiamati dagli impianti sottocutanei. */
        IMPLANTS,
        /** Arriva intera, guidata dall'IA, e si apre per far entrare il pilota. */
        AUTOPILOT,
        /** Moduli lanciati dall'orbita (Veronica). */
        DROP,
        /** Naniti custoditi nel reattore sul petto. */
        NANO;

        /** L'armatura vive dentro un oggetto portatile invece che nell'hangar. */
        public boolean isPortable() {
            return this == SUITCASE || this == NANO;
        }

        /** Il pilota può uscirne e lasciarla in piedi, agli ordini dell'IA. */
        public boolean isAutonomous() {
            return this == AUTOPILOT || this == IMPLANTS || this == DROP;
        }
    }

    public enum Trait {
        NO_FLIGHT, ICING, FIREPROOF, RADIATION, DEEP_SEA, EFFICIENT, HEAVY, SPACE, SELF_REPAIR
    }

    public boolean has(Trait trait) {
        return traits.contains(trait);
    }

    public boolean hasHud() {
        return !ai.equals("none");
    }

    public String modelId() {
        return "mark_" + number;
    }

    public String roman() {
        int[] values = {50, 40, 10, 9, 5, 4, 1};
        String[] symbols = {"L", "XL", "X", "IX", "V", "IV", "I"};
        StringBuilder result = new StringBuilder();
        int rest = number;
        for (int i = 0; i < values.length; i++) {
            while (rest >= values[i]) {
                result.append(symbols[i]);
                rest -= values[i];
            }
        }
        return result.toString();
    }

    /** "Mark XVII" oppure "Mark XVII «Heartbreaker»". */
    public MutableComponent displayName() {
        String text = "Mark " + roman();
        return Component.literal(name.isEmpty() ? text : text + " «" + name + "»");
    }

    public record Tier(int energy, List<Cost> costs) {
    }

    public record Cost(String item, int count) {
    }
}
