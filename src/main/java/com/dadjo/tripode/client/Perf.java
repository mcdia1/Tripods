package com.dadjo.tripode.client;

import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.Map.Entry;

public final class Perf {
    static boolean on;
    private static final Map<String, long[]> spent = new HashMap<>();
    private static final Map<Long, Long> writtenAt = new HashMap<>();
    private static final Map<Long, Long> allocAt = new HashMap<>();
    private static final ThreadMXBean THREADS = (ThreadMXBean)ManagementFactory.getThreadMXBean();

    private Perf() {
    }

    private static long allocated() {
        return THREADS.getThreadAllocatedBytes(Thread.currentThread().getId());
    }

    public static long start() {
        if (!on) {
            return 0L;
        } else {
            long t = System.nanoTime();
            writtenAt.put(t, Vtx.written);
            allocAt.put(t, allocated());
            return t;
        }
    }

    public static void add(String what, long since) {
        if (on) {
            spent.computeIfAbsent(what, k -> new long[1])[0] += System.nanoTime() - since;
            Long w = writtenAt.remove(since);
            if (w != null) {
                spent.computeIfAbsent("v." + what, k -> new long[1])[0] += (Vtx.written - w) * 1000L;
            }

            Long m = allocAt.remove(since);
            if (m != null) {
                spent.computeIfAbsent("m." + what, k -> new long[1])[0] += (allocated() - m) * 1000L / 1024L;
            }
        }
    }

    public static void addNanos(String what, long nanos) {
        if (on) {
            spent.computeIfAbsent(what, k -> new long[1])[0] += nanos;
        }
    }

    public static void count(String what) {
        if (on) {
            spent.computeIfAbsent(what, k -> new long[1])[0] += 1000000L;
        }
    }

    public static void count(String what, long n) {
        if (on) {
            spent.computeIfAbsent(what, k -> new long[1])[0] += 1000000L * n;
        }
    }

    static String report(int frames) {
        StringBuilder s = new StringBuilder();

        for (Entry<String, long[]> e : new TreeMap<>(spent).entrySet()) {
            s.append(String.format(" %s %.2f", e.getKey(), e.getValue()[0] / 1000000.0 / Math.max(1, frames)));
        }

        spent.clear();
        return s.toString();
    }
}
