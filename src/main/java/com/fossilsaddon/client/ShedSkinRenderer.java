package com.fossilsaddon.client;

import com.fossilsaddon.entity.ShedSkin;
import com.fossilsaddon.entity.SnakeSpine;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;

class ShedSkinRenderer extends EntityRenderer<ShedSkin> {
    /** Scale the skin outward to avoid z-fighting during shedding. */
    private static final float LOOSE = 1.05f, FLAT = 0.3f;
    /** Head pivot in the model, in blocks. */
    private static final float HEAD_Y = 4 / 16f, HEAD_Z = SnakeSpine.SLICE_Z[0] / 16f;

    private final TitanoboaBody body = new TitanoboaBody();

    ShedSkinRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(ShedSkin skin) {
        return skin.getTexture();
    }

    @Override
    public void render(ShedSkin skin, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        BakedGeoModel model = GeckoLibCache.getBakedModels().get(TitanoboaModel.GEO);
        if (model == null || !skin.isReady()) return;
        VertexConsumer buffer = buffers.getBuffer(RenderType.entityTranslucent(skin.getTexture()));
        pose.pushPose();
        pose.translate(0, 0.01, 0);
        pose.scale(skin.getSize(), skin.getSize(), skin.getSize());
        body.renderSkin(model, skin, LOOSE, ring -> thickness(skin, ring, partial), pose.last(), buffer, light);

        Vec3 neck = skin.joint(0).scale(1 / skin.getSize());
        float thick = thickness(skin, 0, partial);
        pose.translate(neck.x, neck.y, neck.z);
        pose.scale(LOOSE, thick, LOOSE);
        pose.translate(0, HEAD_Y, 0);
        pose.mulPose(Axis.YP.rotationDegrees(180 - skin.getHeadYaw()));
        pose.mulPose(Axis.XP.rotation(Mth.clamp(skin.getHeadTilt(), -0.7f, 0.7f)));
        pose.translate(0, -HEAD_Y, -HEAD_Z);
        for (String name : new String[]{"Head", "BottomJaw"}) model.getBone(name).ifPresent(bone -> renderBone(bone, pose.last(), buffer, light));
        pose.popPose();
        super.render(skin, yaw, partial, pose, buffers, light);
    }

    private static float thickness(ShedSkin skin, int ring, float partial) {
        return Mth.lerp(TitanoboaPose.smooth(skin.getFlat(ring, partial)), LOOSE, FLAT);
    }

    private static void renderBone(GeoBone bone, PoseStack.Pose pose, VertexConsumer buffer, int light) {
        Vector3f point = new Vector3f(), normal = new Vector3f();
        for (GeoCube cube : bone.getCubes()) {
            for (GeoQuad quad : cube.quads()) {
                if (quad == null) continue;
                pose.normal().transform(normal.set(quad.normal())).normalize();
                for (GeoVertex vertex : quad.vertices()) {
                    pose.pose().transformPosition(point.set(vertex.position()));
                    buffer.vertex(point.x, point.y, point.z, 1, 1, 1, 1, vertex.texU(), vertex.texV(), OverlayTexture.NO_OVERLAY, light, normal.x, normal.y, normal.z);
                }
            }
        }
    }
}
