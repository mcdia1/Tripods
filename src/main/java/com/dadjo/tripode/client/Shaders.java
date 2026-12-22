package com.dadjo.tripode.client;

import java.lang.reflect.Method;

public final class Shaders {
    private static long checkedAt;
    private static boolean active;
    private static Method irisInUse;
    private static Method irisShadows;
    private static Method optifineShaders;
    private static Object iris;
    private static boolean looked;

    private Shaders() {
    }

    static boolean shadowPass() {
        try {
            return irisShadows != null && (Boolean)irisShadows.invoke(iris);
        } catch (Throwable var1) {
            return false;
        }
    }

    public static boolean active() {
        long now = System.currentTimeMillis();
        if (now - checkedAt < 1000L) {
            return active;
        } else {
            checkedAt = now;
            if (!looked) {
                looked = true;

                try {
                    Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                    iris = api.getMethod("getInstance").invoke(null);
                    irisInUse = api.getMethod("isShaderPackInUse");
                    irisShadows = api.getMethod("isRenderingShadowPass");
                } catch (Throwable var7) {
                }

                try {
                    optifineShaders = Class.forName("net.optifine.Config").getMethod("isShaders");
                } catch (Throwable var6) {
                }
            }

            boolean on = false;

            try {
                if (irisInUse != null) {
                    on |= (Boolean)irisInUse.invoke(iris);
                }
            } catch (Throwable var5) {
                on = true;
            }

            try {
                if (optifineShaders != null) {
                    on |= (Boolean)optifineShaders.invoke(null);
                }
            } catch (Throwable var4) {
                on = true;
            }

            active = on;
            return active;
        }
    }
}
