package com.kvit.efcpm.compat;

import com.kvit.efcpm.compat.CpmSkinning.Binding;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tom.cpl.math.Quaternion;
import com.tom.cpl.math.Rotation;
import com.tom.cpl.math.Vec3f;
import com.tom.cpm.client.CustomPlayerModelsClient;
import com.tom.cpm.client.VBufferOut;
import com.tom.cpm.shared.definition.ModelDefinition;
import com.tom.cpm.shared.model.PartRoot;
import com.tom.cpm.shared.model.RootModelElement;
import com.tom.cpm.shared.model.ScaleData;
import com.tom.cpm.shared.model.render.BatchedBuffers;
import com.tom.cpm.shared.model.render.ModelRenderManager;
import com.tom.cpm.shared.model.render.VanillaModelPart;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.neoforged.fml.ModList;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import yesman.epicfight.api.animation.Joint;
import yesman.epicfight.api.client.event.types.render.PrepareModelEvent;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.client.mesh.HumanoidMesh;
import yesman.epicfight.model.armature.HumanoidArmature;

/**
 * Рисует модель Custom Player Models поверх скелета Epic Fight:
 * позы костей Epic Fight превращаются в Binding для каждой части тела, а вершины CPM скиннятся при выводе.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class CpmEpicFight {
    /** Радиус зоны сглаживания у сгиба (в блоках). */
    private static final float BLEND_RADIUS = 0.03125F;
    /** Привязки частей тела на время текущей отрисовки (также служит защитой от повторного входа). */
    private static final ThreadLocal<Map<ModelPart, Binding>> FRAME = new ThreadLocal<>();
    private static Boolean installed;

    private CpmEpicFight() {
    }

    // ------------------------------------------------------------------------------------------ состояние CPM

    public static boolean cpmLoaded() {
        if (installed == null) {
            installed = ModList.get().isLoaded("cpm");
        }
        return installed;
    }

    public static boolean hasActiveCpmModel(AbstractClientPlayer player) {
        ModelDefinition def = definition(player);
        return com.tom.cpm.shared.config.Player.isEnableRendering() && def != null && def.doRender();
    }

    private static ModelDefinition definition(AbstractClientPlayer player) {
        try {
            com.tom.cpm.shared.config.Player profile =
                    CustomPlayerModelsClient.INSTANCE.manager.loadPlayerProfile(player.getGameProfile(), player, null);
            return profile == null ? null : profile.getModelDefinition();
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------------------------------------ масштаб CPM

    /** true пока мы рисуем сами: отключает собственный масштаб CPM (его применяем вручную). */
    public static boolean suppressCpmScale() {
        return FRAME.get() != null;
    }

    /** Применяет масштаб/сдвиг/поворот модели CPM к PoseStack. @return true если что-то применено. */
    private static boolean applyCpmScale(AbstractClientPlayer player, PoseStack poseStack) {
        ModelDefinition def = definition(player);
        if (def == null || !def.doRender()) {
            return false;
        }
        ScaleData scale = def.getScale();
        if (scale == null) {
            return false;
        }
        Vec3f rpos = scale.getRPos();
        Rotation rot = scale.getRRotation();
        Vec3f rscale = scale.getRScale();
        boolean changed = false;
        if (rscale != null) {
            float sx = clampScale(rscale.x);
            float sy = clampScale(rscale.y);
            float sz = clampScale(rscale.z);
            if (sx != 1.0F || sy != 1.0F || sz != 1.0F) {
                poseStack.scale(sx, sy, sz);
                changed = true;
            }
        }
        if (rpos != null && (rpos.x != 0.0F || rpos.y != 0.0F || rpos.z != 0.0F)) {
            poseStack.translate(rpos.x / 16.0F, rpos.y / 16.0F, rpos.z / 16.0F);
            changed = true;
        }
        if (rot != null) {
            Quaternion q = rot.asQ();
            if (q != null) {
                poseStack.mulPose(new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW()));
                changed = true;
            }
        }
        return changed;
    }

    private static float clampScale(float s) {
        return Float.isNaN(s) || s <= 0.0F ? 1.0F : Math.min(s, 16.0F);
    }

    // ------------------------------------------------------------------------------------------ точки входа (миксины)

    /** PrepareModelEvent: рисуем CPM-модель вместо меша Epic Fight. @return true если отрисовано (событие надо отменить). */
    public static boolean renderPreparedModel(PrepareModelEvent event) {
        if (!cpmLoaded()) {
            return false;
        }
        Object original = event.getEntityPatch().getOriginal();
        if (!(original instanceof AbstractClientPlayer player)
                || !(event.getEntityPatch().getArmature() instanceof HumanoidArmature armature)
                || !(event.getMesh() instanceof HumanoidMesh mesh)) {
            return false;
        }
        int overlay = OverlayTexture.pack(OverlayTexture.u(0.0F),
                OverlayTexture.v(player.hurtTime > 0 || player.deathTime > 0));
        PoseStack poseStack = event.getPoseStack();
        Matrix4f savedPose = new Matrix4f(poseStack.last().pose());
        Matrix3f savedNormal = new Matrix3f(poseStack.last().normal());
        boolean scaled;
        try {
            scaled = applyCpmScale(player, poseStack);
        } catch (Throwable t) {
            scaled = false;
        }
        boolean rendered = renderCpm(player, mesh, armature, armature.getPoseMatrices(), poseStack,
                event.getBuffer(), event.getPackedLight(), overlay, false);
        if (!rendered && scaled) {
            poseStack.last().pose().set(savedPose);
            poseStack.last().normal().set(savedNormal);
        }
        return rendered;
    }

    /** Руки от первого лица (вызывается из SkinnedMesh.draw). */
    public static boolean renderFirstPersonCpmArms(HumanoidMesh mesh, PoseStack poseStack, MultiBufferSource buffer,
                                                   int light, int overlay, Armature armature, OpenMatrix4f[] poses) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (cpmLoaded() && player != null && armature instanceof HumanoidArmature humanoid) {
            return renderCpm(player, mesh, humanoid, poses, poseStack, buffer, light, overlay, true);
        }
        return false;
    }

    // ------------------------------------------------------------------------------------------ основная отрисовка

    private static boolean renderCpm(AbstractClientPlayer player, HumanoidMesh mesh, HumanoidArmature armature,
                                     OpenMatrix4f[] poses, PoseStack poseStack, MultiBufferSource buffer,
                                     int light, int overlay, boolean firstPerson) {
        if (FRAME.get() != null) {
            return false; // уже внутри нашей отрисовки
        }
        try {
            if (!hasActiveCpmModel(player)) {
                return false;
            }
            EntityRenderer<?> entityRenderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player);
            if (!(entityRenderer instanceof PlayerRenderer renderer)) {
                return false;
            }
            PlayerModel<AbstractClientPlayer> model = renderer.getModel();
            CustomPlayerModelsClient cpm = CustomPlayerModelsClient.INSTANCE;
            boolean alreadyPrepared = (Object) model.head instanceof ModelRenderManager.RedirectRenderer redirect
                    && redirect.getHolder().def != null;
            if (!alreadyPrepared) {
                cpm.playerRenderPre(player, buffer, model);
            }
            boolean rendered = false;
            Map<ModelPart, PartState> saved = new IdentityHashMap<>();
            float attackTime = model.attackTime;
            float swimAmount = model.swimAmount;
            boolean crouching = model.crouching;
            boolean young = model.young;
            boolean riding = model.riding;
            try {
                poseStack.pushPose();
                try {
                    ModelPart[] parts = {model.head, model.hat, model.body, model.jacket,
                            model.rightArm, model.rightSleeve, model.leftArm, model.leftSleeve,
                            model.rightLeg, model.rightPants, model.leftLeg, model.leftPants};
                    for (ModelPart part : parts) {
                        saved.put(part, PartState.capture(part));
                        if ((Object) part instanceof ModelRenderManager.RedirectRenderer r && r.getParent() instanceof ModelPart parent) {
                            saved.putIfAbsent(parent, PartState.capture(parent));
                        }
                        part.resetPose();
                    }
                    model.attackTime = 0.0F;
                    model.swimAmount = 0.0F;
                    model.crouching = false;
                    model.young = false;
                    model.riding = false;

                    model.head.visible = !mesh.head.isHidden();
                    model.hat.visible = !mesh.hat.isHidden();
                    model.body.visible = !mesh.torso.isHidden();
                    model.jacket.visible = !mesh.jacket.isHidden();
                    model.rightArm.visible = !mesh.rightArm.isHidden();
                    model.rightSleeve.visible = !mesh.rightSleeve.isHidden();
                    model.leftArm.visible = !mesh.leftArm.isHidden();
                    model.leftSleeve.visible = !mesh.leftSleeve.isHidden();
                    model.rightLeg.visible = !mesh.rightLeg.isHidden();
                    model.rightPants.visible = !mesh.rightPants.isHidden();
                    model.leftLeg.visible = !mesh.leftLeg.isHidden();
                    model.leftPants.visible = !mesh.leftPants.isHidden();

                    Matrix3f chestNormal = new Matrix3f(delta(poses, armature.chest));
                    Matrix3f torsoParent = parentOf(poses, armature.rootJoint, armature.torso);
                    Map<ModelPart, Binding> bindings = new IdentityHashMap<>();
                    put(bindings, rigid(poses, armature.head).withParent(chestNormal), model.head, model.hat);
                    put(bindings, bending(poses, armature.chest, armature.torso, hinge(armature.chest)).withParent(torsoParent),
                            model.body, model.jacket);
                    put(bindings, bending(poses, armature.armR, armature.handR, hinge(armature.handR)).withParent(chestNormal),
                            model.rightArm, model.rightSleeve);
                    put(bindings, bending(poses, armature.armL, armature.handL, hinge(armature.handL)).withParent(chestNormal),
                            model.leftArm, model.leftSleeve);
                    put(bindings, bending(poses, armature.thighR, armature.legR, hinge(armature.legR)).withParent(torsoParent),
                            model.rightLeg, model.rightPants);
                    put(bindings, bending(poses, armature.thighL, armature.legL, hinge(armature.legL)).withParent(torsoParent),
                            model.leftLeg, model.leftPants);

                    FRAME.set(bindings);
                    try {
                        poseStack.translate(0.0D, 1.5D, 0.0D);
                        poseStack.scale(-1.0F, -1.0F, 1.0F);
                        if ((Object) model.head instanceof ModelRenderManager.RedirectRenderer r) {
                            r.getHolder().preRenderSetup = false;
                        }
                        RenderType renderType = RenderType.entityTranslucent(renderer.getTextureLocation(player));
                        float alpha = !firstPerson && player.isInvisible() ? 0.15F : 1.0F;
                        model.renderToBuffer(poseStack, buffer.getBuffer(renderType), light, overlay, argb(alpha, 1.0F, 1.0F, 1.0F));
                        if ((Object) model.head instanceof ModelRenderManager.RedirectRenderer r) {
                            r.getHolder().flushBatch();
                        }
                        rendered = true;
                    } finally {
                        if (!alreadyPrepared) {
                            cpm.playerRenderPost(buffer, model);
                        }
                    }
                } finally {
                    FRAME.remove();
                    saved.forEach((part, state) -> state.restore(part));
                    model.attackTime = attackTime;
                    model.swimAmount = swimAmount;
                    model.crouching = crouching;
                    model.young = young;
                    model.riding = riding;
                }
            } finally {
                poseStack.popPose();
            }
            return rendered;
        } catch (Throwable t) {
            FRAME.remove();
            return false;
        }
    }

    // ------------------------------------------------------------------------------------------ вспомогательное

    private static int argb(float a, float r, float g, float b) {
        return ((int) (a * 255.0F) & 255) << 24 | ((int) (r * 255.0F) & 255) << 16
                | ((int) (g * 255.0F) & 255) << 8 | ((int) (b * 255.0F) & 255);
    }

    /** Матрица смещения кости относительно позы покоя, переведённая в систему координат модели CPM. */
    private static Matrix4f delta(OpenMatrix4f[] poses, Joint joint) {
        int id = joint.getId();
        if (id < 0 || id >= poses.length || poses[id] == null) {
            throw new IllegalArgumentException("Missing Epic Fight pose for joint " + joint.getName());
        }
        OpenMatrix4f matrix = new OpenMatrix4f(poses[id]).mulBack(joint.getToOrigin());
        return CpmSkinning.toModelDelta(OpenMatrix4f.exportToMojangMatrix(matrix, new Matrix4f()));
    }

    private static Matrix3f parentOf(OpenMatrix4f[] poses, Joint parent, Joint fallback) {
        try {
            return new Matrix3f(delta(poses, parent));
        } catch (IllegalArgumentException e) {
            return new Matrix3f(delta(poses, fallback));
        }
    }

    /** Высота линии сгиба сустава (в координатах модели). */
    private static float hinge(Joint joint) {
        OpenMatrix4f inverse = OpenMatrix4f.invert(joint.getToOrigin(), null);
        return 1.5F - inverse.m31;
    }

    private static Binding rigid(OpenMatrix4f[] poses, Joint joint) {
        return Binding.rigid(delta(poses, joint));
    }

    private static Binding bending(OpenMatrix4f[] poses, Joint upper, Joint lower, float hinge) {
        return new Binding(delta(poses, upper), delta(poses, lower), hinge, BLEND_RADIUS);
    }

    private static void put(Map<ModelPart, Binding> map, Binding binding, ModelPart... parts) {
        for (ModelPart part : parts) {
            map.put(part, binding);
        }
    }

    // ------------------------------------------------------------------------------------------ вызывается из миксинов CPM

    /** Оборачивает выходной буфер части тела CPM скиннингом, если для неё есть привязка. */
    public static <V> BatchedBuffers.BufferOutput<V> wrapBatch(ModelPart part, BatchedBuffers.BufferOutput<V> output) {
        Map<ModelPart, Binding> bindings = FRAME.get();
        Binding binding = bindings == null ? null : bindings.get(part);
        if (binding == null) {
            return output;
        }
        return CpmSkinning.wrap(output, () -> binding.withOffset(rootOffset(part)));
    }

    /** Смещение корневого элемента модели CPM относительно стандартной части (в блоках). */
    private static Vector3f rootOffset(ModelPart part) {
        try {
            if (!((Object) part instanceof ModelRenderManager.RedirectRenderer redirect)) {
                return new Vector3f();
            }
            ModelDefinition def = redirect.getHolder().def;
            VanillaModelPart vanilla = redirect.getPart();
            if (def == null || vanilla == null) {
                return new Vector3f();
            }
            PartRoot root = def.getModelElementFor(vanilla);
            RootModelElement element = root == null || root.isEmpty() ? null
                    : (root.getMainRoot() != null ? root.getMainRoot() : root.get());
            if (element == null) {
                return new Vector3f();
            }
            Vec3f pos = element.getPos();
            Vec3f base = vanilla.getDefaultSize(def.getSkinType()).getPos();
            return new Vector3f(pos.x - base.x, pos.y - base.y, pos.z - base.z).div(16.0F);
        } catch (Throwable t) {
            return new Vector3f();
        }
    }

    /** Замена ModelPart.render() родителя CPM-части: вершины идут через скиннинг. */
    public static void renderParent(ModelPart self, ModelPart parent, PoseStack poseStack, VertexConsumer consumer,
                                    int light, int overlay, int color) {
        Map<ModelPart, Binding> bindings = FRAME.get();
        Binding binding = bindings == null ? null : bindings.get(self);
        if (binding == null) {
            parent.render(poseStack, consumer, light, overlay, color);
            return;
        }
        BatchedBuffers.BufferOutput<VertexConsumer> output =
                CpmSkinning.wrap(new VBufferOut(light, overlay, poseStack), binding.withOffset(rootOffset(self)));
        SkinningConsumer redirect = new SkinningConsumer(output, consumer);
        parent.render(new PoseStack(), redirect, light, overlay, color);
        redirect.flush();
        output.finish(consumer);
    }

    // ------------------------------------------------------------------------------------------ типы

    /** Снимок положения/поворота/масштаба части модели, чтобы вернуть после нашей отрисовки. */
    private record PartState(float x, float y, float z, float xRot, float yRot, float zRot,
                             float xScale, float yScale, float zScale, boolean visible) {
        static PartState capture(ModelPart part) {
            return new PartState(part.x, part.y, part.z, part.xRot, part.yRot, part.zRot,
                    part.xScale, part.yScale, part.zScale, part.visible);
        }

        void restore(ModelPart part) {
            part.setPos(x, y, z);
            part.xRot = xRot;
            part.yRot = yRot;
            part.zRot = zRot;
            part.xScale = xScale;
            part.yScale = yScale;
            part.zScale = zScale;
            part.visible = visible;
        }
    }

    /**
     * VertexConsumer, который не пишет вершины в буфер, а собирает их и отдаёт в BufferOutput CPM.
     * В 1.21 у VertexConsumer нет endVertex(): вершина считается законченной, когда началась следующая (или в flush()).
     */
    private static final class SkinningConsumer implements VertexConsumer {
        private final BatchedBuffers.BufferOutput<VertexConsumer> output;
        private final VertexConsumer target;
        private float x, y, z;
        private float r = 1.0F, g = 1.0F, b = 1.0F, a = 1.0F;
        private float u, v;
        private float nx, ny, nz;
        private boolean pending;

        SkinningConsumer(BatchedBuffers.BufferOutput<VertexConsumer> output, VertexConsumer target) {
            this.output = output;
            this.target = target;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            flush();
            this.x = x;
            this.y = y;
            this.z = z;
            this.pending = true;
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            this.r = red / 255.0F;
            this.g = green / 255.0F;
            this.b = blue / 255.0F;
            this.a = alpha / 255.0F;
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            this.u = u;
            this.v = v;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this; // overlay задаёт VBufferOut CPM
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this; // свет задаёт VBufferOut CPM
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            this.nx = x;
            this.ny = y;
            this.nz = z;
            return this;
        }

        void flush() {
            if (pending) {
                output.push(target, x, y, z, r, g, b, a, u, v, nx, ny, nz);
                pending = false;
            }
        }
    }
}
