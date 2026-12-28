package com.legacyheroes.suit;

import com.legacyheroes.mark.Mark;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Quando parte e quando arriva ogni sezione dell'armatura, in tick. Server e client leggono la stessa tabella:
 * il primo indossa davvero i pezzi, il secondo li disegna in viaggio.
 */
public final class AssemblyTimeline {
    /** Tempo in cui un pezzo tolto resta visibile mentre vola via. */
    private static final int LEAVING_FLIGHT = 26;
    private static final Map<Mark.Assembly, AssemblyTimeline> ENTERING = new EnumMap<>(Mark.Assembly.class);

    static {
        // Ordine: stivali, gambe, busto, braccia, casco. Coppie {partenza, arrivo}: prima la sinistra, poi la destra
        enter(Mark.Assembly.GANTRY, 130, 8, 24, 11, 27, 27, 45, 30, 48, 50, 70, 72, 88, 75, 91, 94, 112);
        enter(Mark.Assembly.IMPLANTS, 78, 4, 24, 11, 31, 18, 38, 25, 45, 32, 52, 0, 18, 39, 57, 54, 72);
        enter(Mark.Assembly.BRACELETS, 60, 18, 28, 22, 32, 26, 36, 30, 40, 0, 20, 34, 44, 38, 48, 46, 56);
        enter(Mark.Assembly.SUITCASE, 50, 26, 36, 28, 38, 16, 28, 18, 30, 2, 14, 12, 24, 14, 26, 36, 46);
        enter(Mark.Assembly.DROP, 74, 0, 14, 8, 22, 16, 30, 24, 38, 32, 46, 40, 54, 48, 62, 56, 70);
        enter(Mark.Assembly.MANUAL, 46, 0, 10, 3, 13, 9, 19, 12, 22, 18, 28, 25, 35, 28, 38, 34, 44);
        enter(Mark.Assembly.AUTOPILOT, 30, 6, 18, 8, 20, 4, 16, 6, 18, 0, 12, 10, 22, 12, 24, 16, 28);
        // I naniti non viaggiano: qui conta quando il fronte ha coperto ogni sezione
        enter(Mark.Assembly.NANO, 62, 0, 50, 0, 52, 0, 38, 0, 40, 0, 16, 0, 28, 0, 30, 0, 58);
    }

    private final Map<BodyPart, int[]> windows;
    private final int duration;
    private final boolean reversed;

    private AssemblyTimeline(Map<BodyPart, int[]> windows, int duration, boolean reversed) {
        this.windows = windows;
        this.duration = duration;
        this.reversed = reversed;
    }

    private static void enter(Mark.Assembly method, int duration, int... times) {
        Map<BodyPart, int[]> windows = new EnumMap<>(BodyPart.class);
        BodyPart[] parts = BodyPart.values();
        for (int i = 0; i < parts.length; i++) {
            windows.put(parts[i], new int[]{times[i * 2], times[i * 2 + 1]});
        }
        ENTERING.put(method, new AssemblyTimeline(windows, duration, false));
    }

    /** @param seed ordine casuale dei pezzi richiamati in volo: il casco arriva comunque per ultimo */
    public static AssemblyTimeline of(Mark.Assembly method, boolean leaving, long seed) {
        AssemblyTimeline base = ENTERING.get(method);
        if (leaving) {
            return isFlying(method) ? flyingAway() : new AssemblyTimeline(base.windows, base.duration, true);
        }
        return isFlying(method) ? base.shuffled(seed, method == Mark.Assembly.BRACELETS) : base;
    }

    private static boolean isFlying(Mark.Assembly method) {
        return method == Mark.Assembly.IMPLANTS || method == Mark.Assembly.DROP || method == Mark.Assembly.BRACELETS;
    }

    private AssemblyTimeline shuffled(long seed, boolean torsoFirst) {
        List<BodyPart> free = new ArrayList<>(List.of(BodyPart.values()));
        free.remove(BodyPart.HELMET);
        if (torsoFirst) {
            free.remove(BodyPart.TORSO);
        }
        List<BodyPart> order = new ArrayList<>(free);
        Collections.shuffle(order, new Random(seed));
        Map<BodyPart, int[]> result = new EnumMap<>(windows);
        for (int i = 0; i < free.size(); i++) {
            result.put(order.get(i), windows.get(free.get(i)));
        }
        return new AssemblyTimeline(result, duration, false);
    }

    private static AssemblyTimeline flyingAway() {
        Map<BodyPart, int[]> windows = new EnumMap<>(BodyPart.class);
        int start = 0;
        for (int i = BodyPart.values().length - 1; i >= 0; i--) {
            windows.put(BodyPart.values()[i], new int[]{start, start + LEAVING_FLIGHT});
            start += 2;
        }
        return new AssemblyTimeline(windows, start + LEAVING_FLIGHT, false);
    }

    /** true se il tempo scorre all'indietro: il montaggio si ripete al contrario. */
    public boolean isReversed() {
        return reversed;
    }

    public int duration() {
        return duration;
    }

    public int start(BodyPart part) {
        return windows.get(part)[0];
    }

    public int end(BodyPart part) {
        return windows.get(part)[1];
    }

    /** 0 = non ancora partito, 1 = arrivato. */
    public float progress(BodyPart part, float age) {
        int[] window = windows.get(part);
        return Math.max(0.0F, Math.min(1.0F, (age - window[0]) / (window[1] - window[0])));
    }
}
