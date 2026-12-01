package com.kvit.efcpm.mixin;

import com.kvit.efcpm.compat.CpmEpicFight;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tom.cpl.render.VBuffers;
import com.tom.cpm.client.PlayerRenderManager;
import com.tom.cpm.shared.model.render.BatchedBuffers;
import java.util.function.Supplier;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** CPM: вершины частей тела CPM пропускаем через скиннинг по костям Epic Fight. */
@Mixin(targets = "com.tom.cpm.client.PlayerRenderManager$RedirectModelRendererVanilla", remap = false)
public abstract class CpmBatchedRendererMixin {

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Redirect(
            method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V",
            at = @At(value = "INVOKE",
                    target = "Lcom/tom/cpm/client/PlayerRenderManager$RDH;nextBatch(Ljava/util/function/Supplier;Ljava/lang/Object;)Lcom/tom/cpl/render/VBuffers;"),
            require = 1,
            remap = false)
    private VBuffers efcpm$skinBatch(PlayerRenderManager.RDH holder, Supplier supplier, Object argument) {
        ModelPart self = (ModelPart) (Object) this;
        Supplier<BatchedBuffers.BufferOutput<VertexConsumer>> wrapped =
                () -> CpmEpicFight.wrapBatch(self, (BatchedBuffers.BufferOutput<VertexConsumer>) supplier.get());
        return holder.nextBatch((Supplier) wrapped, argument);
    }

    @Redirect(
            method = "renderParent",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/model/geom/ModelPart;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"),
            require = 0,
            remap = false)
    private void efcpm$skinParent(ModelPart parent, PoseStack poseStack, VertexConsumer consumer,
                                  int light, int overlay, int color) {
        CpmEpicFight.renderParent((ModelPart) (Object) this, parent, poseStack, consumer, light, overlay, color);
    }
}
