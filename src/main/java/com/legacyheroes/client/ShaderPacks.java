package com.legacyheroes.client;

import java.lang.reflect.Method;

/** Con uno shader pack di Oculus o Iris attivo alcuni disegni usano una via più semplice, che quegli shader sanno trattare. */
public final class ShaderPacks {
    private static Object api;
    private static Method inUse;
    private static boolean searched;

    private ShaderPacks() {
    }

    public static boolean active() {
        if (!searched) {
            searched = true;
            try {
                Class<?> type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                api = type.getMethod("getInstance").invoke(null);
                inUse = type.getMethod("isShaderPackInUse");
            } catch (ReflectiveOperationException missing) {
                inUse = null;
            }
        }
        if (inUse == null) {
            return false;
        }
        try {
            return (boolean) inUse.invoke(api);
        } catch (ReflectiveOperationException failure) {
            return false;
        }
    }
}
