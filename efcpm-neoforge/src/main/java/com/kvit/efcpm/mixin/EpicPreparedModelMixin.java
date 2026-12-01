package com.kvit.efcpm.mixin;

import com.kvit.efcpm.compat.CpmEpicFight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import yesman.epicfight.api.client.event.types.render.PrepareModelEvent;
import yesman.epicfight.api.event.Event;
import yesman.epicfight.api.event.EventHook;
import yesman.epicfight.client.renderer.patched.entity.PatchedLivingEntityRenderer;

/**
 * Epic Fight: после рассылки PrepareModelEvent пробуем нарисовать CPM-модель.
 * Если получилось, событие отменяется и Epic Fight не рисует свой меш.
 */
@Mixin(value = PatchedLivingEntityRenderer.class, remap = false)
public abstract class EpicPreparedModelMixin {

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Redirect(
            method = "render(Lnet/minecraft/world/entity/LivingEntity;Lyesman/epicfight/world/capabilities/entitypatch/LivingEntityPatch;Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;Lnet/minecraft/client/renderer/MultiBufferSource;Lcom/mojang/blaze3d/vertex/PoseStack;IF)V",
            at = @At(value = "INVOKE",
                    target = "Lyesman/epicfight/api/event/EventHook;post(Lyesman/epicfight/api/event/Event;)Lyesman/epicfight/api/event/Event;"),
            require = 1,
            remap = false)
    private Event efcpm$drawPreparedCpmModel(EventHook hook, Event event) {
        Event result = hook.post(event);
        if (event instanceof PrepareModelEvent prepare && !result.isCanceled()
                && CpmEpicFight.renderPreparedModel(prepare)) {
            result.cancel();
        }
        return result;
    }
}
