package com.legacyheroes.suit;

import com.legacyheroes.item.MarkArmorItem;
import com.legacyheroes.mark.Mark;
import java.util.EnumSet;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Quali sezioni di un'armatura funzionano adesso: ogni pezzo serve anche da solo, appena arriva. */
public final class SuitParts {
    /** I client sanno quali pezzi stanno ancora arrivando dalle proprie animazioni. */
    public static Function<LivingEntity, Set<BodyPart>> clientPending = entity -> Set.of();

    private SuitParts() {
    }

    public static Set<BodyPart> of(LivingEntity entity) {
        Mark mark = SuitPieces.wornMark(entity);
        if (mark == null) {
            return Set.of();
        }
        Set<BodyPart> pending = entity.level().isClientSide ? clientPending.apply(entity)
                : entity instanceof ServerPlayer player ? SuitAssembly.pending(player) : Set.of();
        Set<BodyPart> parts = EnumSet.noneOf(BodyPart.class);
        for (BodyPart part : BodyPart.values()) {
            boolean worn = entity.getItemBySlot(part.slot).getItem() instanceof MarkArmorItem item && item.getMark() == mark;
            if (worn && !pending.contains(part)) {
                parts.add(part);
            }
        }
        return parts;
    }

    public static boolean has(LivingEntity entity, BodyPart part) {
        return of(entity).contains(part);
    }

    /** Volare richiede entrambi gli stivali. */
    public static boolean hasBoots(LivingEntity entity) {
        return of(entity).containsAll(Set.of(BodyPart.LEFT_BOOT, BodyPart.RIGHT_BOOT));
    }

    public static int arms(LivingEntity entity) {
        Set<BodyPart> parts = of(entity);
        return (parts.contains(BodyPart.LEFT_ARM) ? 1 : 0) + (parts.contains(BodyPart.RIGHT_ARM) ? 1 : 0);
    }
}
