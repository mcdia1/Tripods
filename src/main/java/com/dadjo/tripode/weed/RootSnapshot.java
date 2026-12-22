package com.dadjo.tripode.weed;

import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

public record RootSnapshot(BlockPos centre, byte[] age, byte[] from, boolean[] solid, byte[] top, int detail) implements RootShape.World {
    static final int R = 3;
    static final int SIZE = 7;

    private int index(BlockPos p) {
        int dx = p.getX() - this.centre.getX() + 3;
        int dy = p.getY() - this.centre.getY() + 3;
        int dz = p.getZ() - this.centre.getZ() + 3;
        return dx >= 0 && dy >= 0 && dz >= 0 && dx < 7 && dy < 7 && dz < 7 ? (dx * 7 + dy) * 7 + dz : -1;
    }

    @Override
    public int rootAge(BlockPos p) {
        int i = this.index(p);
        return i < 0 ? -1 : this.age[i];
    }

    @Override
    public int from(BlockPos p) {
        int i = this.index(p);
        return i < 0 ? -1 : this.from[i];
    }

    @Override
    public double sink(BlockPos p) {
        int i = this.index(p.below());
        return i >= 0 && this.solid[i] ? Math.max(0, 16 - this.top[i]) / 16.0 : 0.0;
    }

    @Override
    public boolean solid(BlockPos p) {
        int i = this.index(p);
        return i >= 0 && this.solid[i];
    }

    public static RootSnapshot of(BlockAndTintGetter level, BlockPos centre) {
        return of(level, centre, 0);
    }

    public static RootSnapshot of(BlockAndTintGetter level, BlockPos centre, int detail) {
        int n = 343;
        byte[] age = new byte[n];
        byte[] from = new byte[n];
        boolean[] solid = new boolean[n];
        byte[] top = new byte[n];
        MutableBlockPos p = new MutableBlockPos();

        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    p.set(centre.getX() + dx, centre.getY() + dy, centre.getZ() + dz);
                    BlockState s = level.getBlockState(p);
                    int i = ((dx + 3) * 7 + dy + 3) * 7 + dz + 3;
                    if (s.getBlock() instanceof RedRootBlock) {
                        age[i] = (byte)((Integer)s.getValue(RedRootBlock.AGE)).intValue();
                        int f = (Integer)s.getValue(RedRootBlock.FROM);
                        from[i] = (byte)(f == 26 ? -1 : f);
                    } else {
                        age[i] = -1;
                        from[i] = -1;
                        if (!s.isAir()) {
                            VoxelShape shape = s.getCollisionShape(level, p);
                            solid[i] = !shape.isEmpty();
                            if (solid[i]) {
                                top[i] = (byte)Math.max(1L, Math.min(16L, Math.round(shape.max(Axis.Y) * 16.0)));
                            }
                        }
                    }
                }
            }
        }

        return new RootSnapshot(centre.immutable(), age, from, solid, top, detail);
    }

    public static boolean dry(BlockState state) {
        return state != null && state.getBlock() instanceof RedRootBlock && (Boolean)state.getValue(RedRootBlock.DRY);
    }
}
