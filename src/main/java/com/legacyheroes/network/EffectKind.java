package com.legacyheroes.network;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Gli effetti speciali disegnati dai client. */
public enum EffectKind {
    /** Cerchio magico fermo nell'aria. */
    MANDALA,
    /** Le copie di Strange, attorno all'entità. */
    CLONES,
    /** La bolla in cui il tempo è fermo. */
    TIME_FIELD,
    /** Ragnatela che avvolge l'entità. */
    WEB_COCOON,
    /** Le fasce cremisi di Cyttorak. */
    CYTTORAK_BANDS,
    /** Rete che si allarga da un punto. */
    WEB_NET,
    /** Anelli d'aria che avanzano nella direzione indicata. */
    SHOCK_RINGS,
    /** Blocchi del terreno scagliati in aria. */
    DEBRIS,
    /** Il senso di ragno. */
    SPIDER_SENSE,
    /** Il reattore si accende nel petto: anelli e un'onda di luce. */
    REACTOR_IMPLANT,
    /** L'onda di scintille di Thor, a ventaglio. */
    SPARK_WAVE,
    /** Le fruste di fuoco attorno all'entità. */
    FLAME_WHIPS,
    /** Uno stormo di farfalle blu. */
    BUTTERFLIES,
    /** Tromba d'aria che avanza. */
    WHIRLWIND,
    /** Schegge di specchio attorno all'entità. */
    MIRROR;

    private static final double VISIBLE_DISTANCE = 96.0;

    public void send(ServerLevel level, int entityId, Vec3 position, Vec3 direction, float size, int duration, int color) {
        ModNetwork.sendNear(level, position, VISIBLE_DISTANCE, new EffectPacket(this, entityId, position, direction, size, duration, color));
    }

    /** Effetto che segue un'entità. */
    public void on(Entity entity, float size, int duration, int color) {
        send((ServerLevel) entity.level(), entity.getId(), entity.position(), Vec3.ZERO, size, duration, color);
    }
}
