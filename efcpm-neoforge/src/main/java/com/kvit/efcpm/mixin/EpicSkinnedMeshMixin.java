package com.kvit.efcpm.mixin;

import com.kvit.efcpm.compat.CpmEpicFight;
import com.kvit.efcpm.compat.CpmFirstPerson;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import yesman.epicfight.api.client.model.SkinnedMesh;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.client.mesh.HumanoidMesh;

/** Epic Fight: руки первого лица рисуем моделью CPM вместо меша Epic Fight. */
@Mixin(value = SkinnedMesh.class, remap = false)
public abstract class EpicSkinnedMeshMixin {

    @Inject(
            method = "draw(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/RenderType;IFFFFILyesman/epicfight/api/model/Armature;[Lyesman/epicfight/api/utils/math/OpenMatrix4f;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 1,
            remap = false)
    private void efcpm$renderFirstPersonCpm(PoseStack poseStack, MultiBufferSource buffer, RenderType renderType,
                                            int light, float r, float g, float b, float a, int overlay,
                                            Armature armature, OpenMatrix4f[] poses, CallbackInfo ci) {
        if ((Object) this instanceof HumanoidMesh mesh
                && CpmFirstPerson.consume(mesh, poseStack)
                && CpmEpicFight.renderFirstPersonCpmArms(mesh, poseStack, buffer, light, overlay, armature, poses)) {
            ci.cancel();
        }
    }
}
