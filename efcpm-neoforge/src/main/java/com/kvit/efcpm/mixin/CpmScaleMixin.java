package com.kvit.efcpm.mixin;

import com.kvit.efcpm.compat.CpmEpicFight;
import com.tom.cpm.shared.definition.ModelDefinition;
import com.tom.cpm.shared.model.ScaleData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** CPM: пока рисуем через Epic Fight, масштаб CPM не применяется второй раз (мы применяем его сами). */
@Mixin(targets = "com.tom.cpm.shared.model.render.ModelRenderManager$RedirectHolder", remap = false)
public abstract class CpmScaleMixin {

    @Redirect(
            method = "setupTransform",
            at = @At(value = "INVOKE",
                    target = "Lcom/tom/cpm/shared/definition/ModelDefinition;getScale()Lcom/tom/cpm/shared/model/ScaleData;"),
            require = 1,
            remap = false)
    private ScaleData efcpm$skipScale(ModelDefinition definition) {
        return CpmEpicFight.suppressCpmScale() ? null : definition.getScale();
    }
}
