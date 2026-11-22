package com.dannykim.dtbetterend.systems.genfeature;

import com.ferreusveritas.dynamictrees.api.TreeHelper;
import com.ferreusveritas.dynamictrees.block.branch.BranchBlock;
import com.ferreusveritas.dynamictrees.systems.genfeature.GenFeature;
import com.ferreusveritas.dynamictrees.systems.genfeature.GenFeatureConfiguration;
import com.ferreusveritas.dynamictrees.systems.genfeature.context.PostGenerationContext;
import com.ferreusveritas.dynamictrees.systems.genfeature.context.PostGrowContext;
import com.ferreusveritas.dynamictrees.systems.genfeature.context.PreGenerationContext;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class BaseTrunkClearanceGenFeature extends GenFeature {
    private record Removed(BlockState state, BlockState below) {}
    private record ClearedBlocks(WeakReference<LevelAccessor> level, BlockPos root, Map<BlockPos, Removed> positions) {}
    private final ThreadLocal<ClearedBlocks> pending = new ThreadLocal<>();

    public BaseTrunkClearanceGenFeature(ResourceLocation registryName) { super(registryName); }
    @Override protected void registerProperties() {}

    @Override
    protected BlockPos preGenerate(GenFeatureConfiguration configuration, PreGenerationContext context) {
        pending.remove();
        if (!context.isWorldGen()) return context.pos();
        pending.set(new ClearedBlocks(new WeakReference<>(context.level()), context.pos().immutable(), new HashMap<>()));
        return context.pos();
    }

    public void rememberRemovedBlock(LevelAccessor level, BlockPos pos) {
        ClearedBlocks previous = pending.get();
        if (previous == null || previous.level().get() != level || !level.hasChunkAt(pos)) return;
        BlockState state = level.getBlockState(pos);
        if (!state.isAir() && Block.isShapeFullBlock(state.getCollisionShape(level, pos))) {
            previous.positions().putIfAbsent(pos.immutable(), new Removed(state, level.getBlockState(pos.below())));
        }
    }

    @Override
    protected boolean postGenerate(GenFeatureConfiguration configuration, PostGenerationContext context) {
        boolean changed = reconcileTrunk(context.level(), context.pos().above(), context.radius());
        ClearedBlocks previous = pending.get();
        pending.remove();
        if (previous == null || previous.level().get() != context.level() || !previous.root().equals(context.pos())
                || !(context.level() instanceof WorldGenLevel world)) return changed;
        Map<Long, BlockPos> lowest = new HashMap<>(); Map<Long, BlockPos> highest = new HashMap<>();
        for (BlockPos pos : previous.positions().keySet()) {
            long column = BlockPos.asLong(pos.getX(), 0, pos.getZ());
            if (!lowest.containsKey(column) || pos.getY() < lowest.get(column).getY()) lowest.put(column, pos);
            if (!highest.containsKey(column) || pos.getY() > highest.get(column).getY()) highest.put(column, pos);
        }
        for (long column : lowest.keySet()) {
            BlockPos removed = lowest.get(column); Removed original = previous.positions().get(removed); BlockPos target = removed.below();
            BlockState cover = world.getBlockState(removed);
            if (cover.equals(original.state()) || !world.getBlockState(target).equals(original.below())
                    || Block.isFaceFull(cover.getShape(world, removed), Direction.DOWN)) continue;
            changed |= world.setBlock(target, previous.positions().get(highest.get(column)).state(), Block.UPDATE_CLIENTS);
        }
        return changed;
    }

    @Override protected boolean postGrow(GenFeatureConfiguration c, PostGrowContext x) { return reconcileTrunk(x.level(), x.treePos(), 0); }
    private static boolean reconcileTrunk(LevelAccessor level, BlockPos pos, int generatedRadius) {
        BlockState base = level.getBlockState(pos); int baseRadius = TreeHelper.getRadius(level, pos); int upper = 0;
        for (int y = 0; y <= 4; y++) upper = Math.max(upper, TreeHelper.getRadius(level, pos.above(y)));
        int required = Math.max(generatedRadius, Math.max(baseRadius, upper));
        if (required > baseRadius && base.getBlock() instanceof BranchBlock branch) { branch.setRadius(level, pos, required, null); return true; }
        return false;
    }
}
