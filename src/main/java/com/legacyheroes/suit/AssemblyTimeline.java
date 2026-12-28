package com.legacyheroes.suit;

import com.legacyheroes.mark.Mark;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * Quando parte e quando arriva ogni sezione dell'armatura, in tick. Server e client leggono la stessa tabella:
 * il primo indossa davvero i pezzi, il secondo li disegna in viaggio.
 */
public final class AssemblyTimeline {
    /** Tempo in cui un pezzo tolto resta visibile mentre si allontana. */
    private static final int LEAVING_FLIGHT = 26;
    private static final Map<Mark.Assembly, AssemblyTimeline> ENTERING = new EnumMap<>(Mark.Assembly.class);
    private static final Map<Mark.Assembly, AssemblyTimeline> LEAVING = new EnumMap<>(Mark.Assembly.class);

    static {
        // Ordine: stivali, gambe, busto, braccia, casco. Coppie {partenza, arrivo}: prima la sinistra, poi la destra
        enter(Mark.Assembly.GANTRY, 170, 14, 34, 18, 38, 40, 62, 44, 66, 68, 92, 94, 114, 98, 118, 120, 142);
        enter(Mark.Assembly.IMPLANTS, 64, 14, 36, 18, 40, 22, 44, 26, 48, 30, 52, 4, 26, 0, 22, 38, 58);
        enter(Mark.Assembly.BRACELETS, 52, 28, 38, 30, 40, 22, 32, 24, 34, 0, 20, 18, 28, 20, 30, 36, 46);
        enter(Mark.Assembly.SUITCASE, 50, 26, 36, 28, 38, 16, 28, 18, 30, 2, 14, 12, 24, 14, 26, 36, 46);
        enter(Mark.Assembly.DROP, 68, 0, 14, 5, 19, 14, 28, 19, 33, 28, 42, 38, 50, 42, 54, 48, 62);
        enter(Mark.Assembly.MANUAL, 46, 0, 10, 3, 13, 9, 19, 12, 22, 18, 28, 25, 35, 28, 38, 34, 44);
        // I naniti coprono tutto il corpo insieme: nessun pezzo viaggia
        enter(Mark.Assembly.NANO, 62, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
        for (Mark.Assembly method : Mark.Assembly.values()) {
            LEAVING.put(method, leaving(method));
        }
    }

    private final Map<BodyPart, int[]> windows;
    private final int duration;

    private AssemblyTimeline(Map<BodyPart, int[]> windows, int duration) {
        this.windows = windows;
        this.duration = duration;
    }

    private static void enter(Mark.Assembly method, int duration, int... times) {
        Map<BodyPart, int[]> windows = new EnumMap<>(BodyPart.class);
        BodyPart[] parts = BodyPart.values();
        for (int i = 0; i < parts.length; i++) {
            windows.put(parts[i], new int[]{times[i * 2], times[i * 2 + 1]});
        }
        ENTERING.put(method, new AssemblyTimeline(windows, duration));
    }

    /** La piattaforma ripete il montaggio al contrario; altrove i pezzi si staccano uno dopo l'altro. */
    private static AssemblyTimeline leaving(Mark.Assembly method) {
        AssemblyTimeline entering = ENTERING.get(method);
        if (method == Mark.Assembly.NANO) {
            return new AssemblyTimeline(entering.windows, 40);
        }
        Map<BodyPart, int[]> windows = new EnumMap<>(BodyPart.class);
        if (method == Mark.Assembly.GANTRY) {
            entering.windows.forEach((part, window) -> windows.put(part,
                    new int[]{entering.duration - window[1], entering.duration - window[0]}));
            return new AssemblyTimeline(windows, entering.duration);
        }
        int start = 0;
        for (int i = BodyPart.values().length - 1; i >= 0; i--) {
            windows.put(BodyPart.values()[i], new int[]{start, start + LEAVING_FLIGHT});
            start += 2;
        }
        return new AssemblyTimeline(windows, start + LEAVING_FLIGHT);
    }

    public static AssemblyTimeline of(Mark.Assembly method, boolean leaving) {
        return (leaving ? LEAVING : ENTERING).get(method);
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
        if (window[1] == window[0]) {
            return 1.0F;
        }
        return Math.max(0.0F, Math.min(1.0F, (age - window[0]) / (window[1] - window[0])));
    }

    /** Il tick in cui il server indossa davvero lo slot: quando arriva la sua prima sezione. */
    public int arrival(EquipmentSlot slot) {
        return windows.entrySet().stream().filter(entry -> entry.getKey().slot == slot)
                .mapToInt(entry -> entry.getValue()[1]).min().orElse(0);
    }
}
