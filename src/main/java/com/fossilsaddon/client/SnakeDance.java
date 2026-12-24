package com.fossilsaddon.client;

import com.fossilsaddon.entity.SnakeSpine;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

final class SnakeDance {
    private static final float LENGTH = 3.5f, STEEP = 1.36f, SWAY = 0.4f;
    private static final int STEPS = 8;

    private SnakeDance() {
    }

    static float soft(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    private static float fromNose(int ring) {
        return (SnakeSpine.HEAD_LENGTH + SnakeSpine.SLICE_Z[ring] - SnakeSpine.SLICE_Z[0]) / 16;
    }

    /**
     * Raises the front rings; "rise" and "groove" go from 0 to 1, "beat" is in radians. The back of the body
     * stays still.
     */
    static void raise(Vector3f[] rings, float rise, float groove, float beat) {
        if (rise <= 0) return;
        int foot = 1;
        while (foot < rings.length - 1 && fromNose(foot) < LENGTH) foot++;
        Vector3f spot = new Vector3f(rings[foot]), older = new Vector3f(rings[foot]), way = new Vector3f(), ahead = new Vector3f(0, 0, -1);
        for (int i = foot - 1; i >= 0; i--) {
            rings[i].sub(older, way);
            older.set(rings[i]);
            float length = way.length(), flat = (float) Math.sqrt(way.x * way.x + way.z * way.z);
            if (flat > 1e-4f) ahead.set(way.x / flat, 0, way.z / flat);
            for (int step = 1; step <= STEPS; step++) {
                float along = Mth.clamp(LENGTH - Mth.lerp(step / (float) STEPS, fromNose(i + 1), fromNose(i)), 0, LENGTH);
                float angle = rise * STEEP * soft(along / 1.7f) * (1 - soft((along - LENGTH + 1.45f) / 1.4f));
                float forward = Mth.lerp(rise, flat, length) * Mth.cos(angle) / STEPS;
                spot.add(ahead.x * forward, way.y / STEPS * (1 - rise) + length * Mth.sin(angle) / STEPS, ahead.z * forward);
            }
            float part = Mth.clamp((LENGTH - fromNose(i)) / LENGTH, 0, 1), side = SWAY * groove * soft(part) * Mth.sin(beat - 0.9f * part);
            rings[i].set(spot).add(-ahead.z * side, 0, ahead.x * side);
        }
    }
}
