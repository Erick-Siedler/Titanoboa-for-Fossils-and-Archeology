package com.fossilsaddon.client;

import com.fossilsaddon.FossilsAddon;
import com.fossilsaddon.entity.SnakeSpine;
import com.fossilsaddon.entity.Titanoboa;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;

/** {@link SnakeSpine} positions the neck. Blockbench controls the tongue independently of the head pose. */
public class TitanoboaModel extends GeoModel<Titanoboa> {
    static final ResourceLocation GEO = id("geo/entity/titanoboa_body.geo.json");
    private static final ResourceLocation ANIMATION = id("animations/entity/titanoboa.animation.json");
    private static final float MAX_LOOK = 0.7f;
    private static final float HEAD_TO_ORIGIN = SnakeSpine.HEAD_LENGTH - SnakeSpine.SLICE_Z[0];

    private final Matrix3f matrix = new Matrix3f();
    private final TitanoboaPose pose = new TitanoboaPose();
    private final Vector3f[] rings = new Vector3f[SnakeSpine.SLICES + 1];

    TitanoboaModel() {
        for (int i = 0; i < rings.length; i++) rings[i] = new Vector3f();
    }

    private static ResourceLocation id(String path) {
        return FossilsAddon.id(path);
    }

    @Override
    public ResourceLocation getModelResource(Titanoboa snake) {
        return GEO;
    }

    @Override
    public ResourceLocation getTextureResource(Titanoboa snake) {
        return snake.getTexture();
    }

    @Override
    public ResourceLocation getAnimationResource(Titanoboa snake) {
        return ANIMATION;
    }

    @Override
    public void setCustomAnimations(Titanoboa snake, long instanceId, AnimationState<Titanoboa> state) {
        SnakeSpine spine = snake.spine;
        if (!spine.isReady()) return;
        float partial = state.getPartialTick();
        float bodyDegrees = Mth.rotLerp(partial, snake.yBodyRotO, snake.yBodyRot), body = bodyDegrees * Mth.DEG_TO_RAD;
        double originY = Mth.lerp(partial, snake.yOld, snake.getY()), pixels = 16 / snake.getScale();

        // Sideways lean of the neck (the body is drawn by TitanoboaBody)
        Vec3 start = spine.joint(0, partial), end = spine.joint(1, partial);
        float neck = body - (float) Mth.atan2(end.x - start.x, start.z - end.z);

        // The head looks at the target, without bending too much compared to the neck
        GeoBone head = getBone("Head").orElse(null);
        if (head == null) return;
        neck = Mth.wrapDegrees(neck * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
        float look = -Mth.wrapDegrees(Mth.rotLerp(partial, snake.yHeadRotO, snake.yHeadRot) - bodyDegrees) * Mth.DEG_TO_RAD;
        float lookUp = -Mth.lerp(partial, snake.xRotO, snake.getXRot()) * Mth.DEG_TO_RAD;
        pose.read(snake, partial);
        look = look * (1 - pose.down) * (1 - pose.asleep) + pose.danceLook();
        lookUp *= (1 - pose.down) * (1 - pose.asleep) * (1 - pose.dance); // already at player height
        Vector3f risen = new Vector3f();
        if (pose.dance > 0) {
            TitanoboaBody.rings(snake, partial, rings);
            Vector3f before = new Vector3f(rings[0]);
            SnakeDance.raise(rings, pose.dance, pose.groove, pose.beat);
            rings[0].sub(before, risen);
        }
        float raise = pose.raise(0, SnakeSpine.NECK_WIDTH / 32, SnakeSpine.NECK_HEIGHT / 16);
        head.setPosY((float) ((start.y - originY) * pixels) + (raise + pose.lift + risen.y) * 16);
        head.setPosX(-risen.x * 16); // in GeckoLib the bone x is mirrored
        head.setPosZ(HEAD_TO_ORIGIN + (risen.z - pose.go) * 16);
        getBone("BottomJaw").ifPresent(jaw -> jaw.setRotX(-pose.jaw));
        if (pose.asleep > 0) getBone("tongue").ifPresent(tongue -> tongue.setPosZ(Mth.lerp(pose.asleep, tongue.getPosZ(), 8))); // tongue tucked in
        if (pose.down > 0) getBone("tongue").ifPresent(tongue -> tongue.setPosZ(Mth.lerp(pose.down, tongue.getPosZ(), 2))); // tongue out
        rotate(head, new Quaternionf().rotationY(Mth.clamp(look, neck - MAX_LOOK, neck + MAX_LOOK)).rotateX(Mth.clamp(lookUp + spine.headTilt(partial) + pose.up, -MAX_LOOK, MAX_LOOK)).rotateZ(pose.roll(0) + pose.danceRoll()));
    }

    private void rotate(GeoBone bone, Quaternionf turn) {
        matrix.set(turn);
        bone.setRotX((float) Math.atan2(matrix.m12, matrix.m22));
        bone.setRotY((float) Math.asin(Mth.clamp(-matrix.m02, -1, 1)));
        bone.setRotZ((float) Math.atan2(matrix.m01, matrix.m00));
    }
}
