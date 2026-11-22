package com.dannykim.dtbetterend.mixin;

import com.dannykim.dtbetterend.systems.ModFeatures;
import com.ferreusveritas.dynamictrees.block.branch.ThickBranchBlock;
import com.ferreusveritas.dynamictrees.block.branch.TrunkShellBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ThickBranchBlock.class, remap = false)
public abstract class ThickBranchClearanceMixin {
    @Inject(method = "getReplaceability", at = @At("RETURN"), cancellable = true)
    private void dtbetterend$allowShell(LevelAccessor level, BlockPos pos, BlockPos core,
                                        CallbackInfoReturnable<Enum<?>> result) {
        Enum<?> classification = result.getReturnValue();
        ThickBranchBlock branch = (ThickBranchBlock) (Object) this;
        for (var feature : branch.getFamily().getCommonSpecies().getGenFeatures()) {
            if (feature.getGenFeature() == ModFeatures.BASE_TRUNK_CLEARANCE) {
                var state = level.getBlockState(pos);
                boolean blocking = classification.name().equals("BLOCKING");
                boolean worldGenSoil = branch.getFamily().getCommonSpecies()
                        .isAcceptableSoilForWorldgen(level, pos, state);
                if (!blocking && !worldGenSoil) return;
                if (!state.getFluidState().isEmpty() || state.getBlock() instanceof TrunkShellBlock) return;
                ModFeatures.BASE_TRUNK_CLEARANCE.rememberRemovedBlock(level, pos);
                if (!blocking) return;
                result.setReturnValue(Enum.valueOf(classification.getDeclaringClass(), "REPLACEABLE"));
                return;
            }
        }
    }
}
