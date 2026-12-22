package com.dadjo.tripode.weed;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedData.Factory;

public final class RootTips {
    private static final int MOST_SEEDS = 400;
    private static final Map<Level, RootTips.Store> ON_SCREEN = new WeakHashMap<>();

    private RootTips() {
    }

    static RootTips.Store of(Level l) {
        if (l instanceof ServerLevel sl) {
            RootTips.Data d = RootTips.Data.get(sl);
            d.store.data = d;
            return d.store;
        } else {
            return ON_SCREEN.computeIfAbsent(l, k -> new RootTips.Store());
        }
    }

    static RootTips.Tip take(Level l, BlockPos p) {
        RootTips.Store s = of(l);
        RootTips.Tip t = s.tips.remove(p);
        if (t != null) {
            s.changed();
        }

        return t;
    }

    static void put(Level l, BlockPos p, RootTips.Tip t) {
        RootTips.Store s = of(l);
        s.tips.put(p.immutable(), t);
        s.changed();
    }

    static void seeded(Level l, BlockPos p) {
        RootTips.Store s = of(l);
        s.seeds.add(p.immutable());

        while (s.seeds.size() > 400) {
            s.seeds.remove(0);
        }

        s.changed();
    }

    static List<BlockPos> nearSeeds(Level l, BlockPos p, double within, int most) {
        RootTips.Store s = of(l);
        List<BlockPos> found = new ArrayList<>();
        boolean gone = s.seeds.removeIf(qx -> l.isLoaded(qx) && !(l.getBlockState(qx).getBlock() instanceof RedRootBlock));
        if (gone) {
            s.changed();
        }

        for (BlockPos q : s.seeds) {
            if (!q.equals(p) && Math.hypot(q.getX() - p.getX(), q.getZ() - p.getZ()) < within && Math.abs(q.getY() - p.getY()) < within / 2.0) {
                found.add(q);
            }
        }

        found.sort((a, b) -> Double.compare(a.distSqr(p), b.distSqr(p)));
        return found.size() > most ? found.subList(0, most) : found;
    }

    public static final class Data extends SavedData {
        final RootTips.Store store = new RootTips.Store();

        static RootTips.Data get(ServerLevel sl) {
            return (RootTips.Data)sl.getDataStorage().computeIfAbsent(new Factory<>(RootTips.Data::new, RootTips.Data::load, null), "tripode_root_tips");
        }

        static RootTips.Data load(CompoundTag tag, Provider lookup) {
            RootTips.Data d = new RootTips.Data();

            for (Tag e : tag.getList("Tips", 10)) {
                CompoundTag c = (CompoundTag)e;
                BlockPos aim = c.contains("Aim") ? BlockPos.of(c.getLong("Aim")) : null;
                RootTips.Tip t = new RootTips.Tip(c.getDouble("X"), c.getDouble("Y"), c.getDouble("Z"), c.getDouble("Yaw"), c.getDouble("Left"), aim);
                t.runner = c.getBoolean("Runner");
                d.store.tips.put(BlockPos.of(c.getLong("At")), t);
            }

            for (long q : tag.getLongArray("Seeds")) {
                d.store.seeds.add(BlockPos.of(q));
            }

            return d;
        }

        public CompoundTag save(CompoundTag tag, Provider lookup) {
            ListTag list = new ListTag();

            for (Entry<BlockPos, RootTips.Tip> e : this.store.tips.entrySet()) {
                RootTips.Tip t = e.getValue();
                CompoundTag c = new CompoundTag();
                c.putLong("At", e.getKey().asLong());
                c.putDouble("X", t.x);
                c.putDouble("Y", t.y);
                c.putDouble("Z", t.z);
                c.putDouble("Yaw", t.yaw);
                c.putDouble("Left", t.left);
                c.putBoolean("Runner", t.runner);
                if (t.aim != null) {
                    c.putLong("Aim", t.aim.asLong());
                }

                list.add(c);
            }

            tag.put("Tips", list);
            tag.putLongArray("Seeds", this.store.seeds.stream().mapToLong(BlockPos::asLong).toArray());
            return tag;
        }
    }

    static final class Store {
        final Map<BlockPos, RootTips.Tip> tips = new HashMap<>();
        final List<BlockPos> seeds = new ArrayList<>();
        RootTips.Data data;

        void changed() {
            if (this.data != null) {
                this.data.setDirty();
            }
        }
    }

    static final class Tip {
        double x;
        double y;
        double z;
        double yaw;
        double left;
        BlockPos aim;
        boolean runner;

        Tip(double x, double y, double z, double yaw, double left, BlockPos aim) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.left = left;
            this.aim = aim;
            this.runner = aim != null;
        }

        RootTips.Tip copy() {
            RootTips.Tip t = new RootTips.Tip(this.x, this.y, this.z, this.yaw, this.left, this.aim);
            t.runner = this.runner;
            return t;
        }
    }
}
