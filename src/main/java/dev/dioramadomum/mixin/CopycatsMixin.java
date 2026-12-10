package dev.dioramadomum.mixin;

import dev.dioramadomum.Enganche;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Se engancha al soporte de Create Copycats de Diorama: "de qué material está hecho este bloque". */
@Pseudo
@Mixin(targets = "dev.diorama.data.Copycats", remap = false)
public abstract class CopycatsMixin {

    @Inject(method = "installed()Z", at = @At("RETURN"), cancellable = true, require = 0)
    private static void dioramaDomum$instalado(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && Enganche.alPreguntarInstalado(false)) cir.setReturnValue(true);
    }

    @Inject(method = "material(Lnet/minecraft/world/level/block/entity/BlockEntity;)Lnet/minecraft/world/level/block/state/BlockState;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private static void dioramaDomum$material(BlockEntity be, CallbackInfoReturnable<BlockState> cir) {
        BlockState m = Enganche.alPedirMaterial(be);
        if (m != null) cir.setReturnValue(m);
    }
}
