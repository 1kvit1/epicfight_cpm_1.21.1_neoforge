package com.kvit.efcpm.mixin;

import com.kvit.efcpm.compat.CpmFirstPerson;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import yesman.epicfight.client.renderer.FirstPersonRenderer;
import yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch;

/**
 * Epic Fight: отмечаем, какая меш-пара рисуется от первого лица (для EpicSkinnedMeshMixin),
 * и сбрасываем отметку по окончании отрисовки и перед слоями брони/предметов.
 */
@Mixin(value = FirstPersonRenderer.class, remap = false)
public abstract class EpicFirstPersonMixin {

    private static final String RENDER =
            "render(Lnet/minecraft/client/player/LocalPlayer;Lyesman/epicfight/client/world/capabilites/entitypatch/player/LocalPlayerPatch;Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;Lnet/minecraft/client/renderer/MultiBufferSource;Lcom/mojang/blaze3d/vertex/PoseStack;IF)V";
    private static final String RENDER_LAYER =
            "renderLayer(Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;Lyesman/epicfight/client/world/capabilites/entitypatch/player/LocalPlayerPatch;Lnet/minecraft/client/player/LocalPlayer;[Lyesman/epicfight/api/utils/math/OpenMatrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lcom/mojang/blaze3d/vertex/PoseStack;IF)V";

    @Inject(method = RENDER, at = @At("HEAD"), require = 1, remap = false)
    private void efcpm$beginFirstPerson(LocalPlayer player, LocalPlayerPatch patch, LivingEntityRenderer<?, ?> renderer,
                                        MultiBufferSource buffer, PoseStack poseStack, int light, float partialTick,
                                        CallbackInfo ci) {
        FirstPersonRenderer self = (FirstPersonRenderer) (Object) this;
        CpmFirstPerson.begin(self.getMeshProvider(patch).get(), poseStack);
    }

    @Inject(method = RENDER, at = @At("RETURN"), require = 1, remap = false)
    private void efcpm$endFirstPerson(CallbackInfo ci) {
        CpmFirstPerson.clear();
    }

    @Inject(method = RENDER_LAYER, at = @At("HEAD"), require = 1, remap = false)
    private void efcpm$keepArmorAndItems(CallbackInfo ci) {
        CpmFirstPerson.clear();
    }
}
