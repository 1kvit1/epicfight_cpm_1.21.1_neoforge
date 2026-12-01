package com.kvit.efcpm.compat;

/**
 * Отметка "сейчас в первом лице рисуется именно эта меш-пара": FirstPersonRenderer.render() вызывает begin(),
 * а SkinnedMesh.draw() для той же сетки и того же PoseStack вызывает consume().
 */
public final class CpmFirstPerson {
    private static final ThreadLocal<Draw> CURRENT = new ThreadLocal<>();

    private record Draw(Object mesh, Object stack) {
    }

    private CpmFirstPerson() {
    }

    public static void begin(Object mesh, Object stack) {
        if (mesh == null || stack == null) {
            clear();
            return;
        }
        CURRENT.set(new Draw(mesh, stack));
    }

    public static boolean consume(Object mesh, Object stack) {
        Draw draw = CURRENT.get();
        if (draw == null || draw.mesh() != mesh || draw.stack() != stack) {
            return false;
        }
        clear();
        return true;
    }

    public static void clear() {
        CURRENT.remove();
    }
}
