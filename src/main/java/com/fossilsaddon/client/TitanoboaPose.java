package com.fossilsaddon.client;

import com.fossilsaddon.entity.Titanoboa;
import net.minecraft.util.Mth;

/** Pose keyframes use seconds, model blocks and degrees. */
final class TitanoboaPose {
    private static final float[][] BITE_GO = {{0, 0}, {.12f, -.2f}, {.34f, .6f}, {.46f, .6f}, {.7f, 0}};
    private static final float[][] BITE_JAW = {{0, 0}, {.2f, 46}, {.27f, 46}, {.35f, 0}};
    private static final float[][] BITE_UP = {{0, 0}, {.2f, 14}, {.34f, -7}, {.46f, -7}, {.7f, 0}};
    private static final float[][] BITE_LIFT = {{0, 0}, {.2f, .3f}, {.34f, .16f}, {.7f, 0}};
    private static final float[][] CHEW_JAW = {{0, 0}, {.25f, 4}, {.5f, 35}, {.75f, 3}, {1, 35}, {1.25f, 6}, {1.5f, 0}};
    private static final float[][] CHEW_UP = {{0, 0}, {.25f, -4}, {.5f, -9}, {1, 8}, {1.25f, -9}, {1.5f, 0}};
    private static final float FALL_ANGLE = 1.25f;
    private static final int FALL_RINGS = 15;
    private static final float PIXEL = 1 / 16f;

    /** 0 = upright, 1 = fallen. */
    float down;
    /** 0 = awake, 1 = asleep. */
    float asleep;
    private float time;
    /** How far the head moves forward and up, and its angles (radians). */
    float go, lift, up, jaw;
    /** Rise and sway range from 0 to 1. Phase advances by 2π every 4.8 seconds. */
    float dance, groove, beat;

    void read(Titanoboa snake, float partial) {
        down = smooth(snake.getFall(partial));
        float bite = snake.getBiteTime(partial), chew = snake.getChewTime(partial), feeder = smooth(snake.getRaised(partial));
        time = (snake.tickCount + partial) / 20;
        asleep = smooth(snake.getAsleep(partial));
        go = at(BITE_GO, bite) + 0.35f * feeder;
        lift = at(BITE_LIFT, bite) + Math.min(1 / snake.getScale(), 1.3f) * feeder; // the feeder rim is one block high
        up = (at(BITE_UP, bite) + at(CHEW_UP, chew)) * Mth.DEG_TO_RAD * (1 - down) - 0.16f * feeder;
        dance = SnakeDance.soft(snake.getDance(partial)) * (1 - down);
        groove = dance * SnakeDance.soft(snake.getGroove(partial));
        beat = snake.getDanceTime(partial) * Mth.TWO_PI / 4.8f;
        up += -.12f * dance + .03f * groove * Mth.sin(2 * beat);
        jaw = Math.max(at(BITE_JAW, bite), at(CHEW_JAW, chew));
        jaw = Mth.lerp(down, jaw, 15 + 2 * Mth.cos(time * Mth.TWO_PI / 4)) * Mth.DEG_TO_RAD;
    }

    float danceLook() {
        return .1f * groove * Mth.sin(beat - 1.3f);
    }

    float danceRoll() {
        return .07f * groove * Mth.sin(beat - 1.1f);
    }

    float breath(float along) {
        float size = Mth.lerp(down, Mth.lerp(asleep, .012f, .025f), .04f);
        return 1 + size * Mth.sin(time * Mth.TWO_PI / 4.2f - along * .012f) * smooth(along / 40) * smooth((170 - along) / 60);
    }

    /** How far this body ring is tipped over, in radians. Ring 0 is the neck, next to the head. */
    float roll(int ring) {
        return FALL_ANGLE * down * (1 - smooth(ring / (float) FALL_RINGS));
    }

    float raise(int ring, float halfWide, float tall) {
        float angle = roll(ring), sin = Mth.sin(angle), cos = Mth.cos(angle), rest = halfWide * sin + tall / 2 * cos;
        float head = Math.max(6 * sin + 2 * cos, 4 * sin + (4 + 15 * Mth.sin(jaw) * down) * cos) * PIXEL;
        return rest - tall / 2 + Math.max(head - rest, 0) * down * (1 - smooth(ring / 6f));
    }

    float bite(float amount, int ring) {
        return amount == 0 ? 0 : amount * (1 - smooth(ring / 9f));
    }

    private static float at(float[][] keys, float time) {
        if (time < 0 || time >= keys[keys.length - 1][0]) return 0;
        for (int i = 1; i < keys.length; i++) {
            if (time < keys[i][0]) return Mth.lerp(smooth((time - keys[i - 1][0]) / (keys[i][0] - keys[i - 1][0])), keys[i - 1][1], keys[i][1]);
        }
        return 0;
    }

    static float smooth(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
