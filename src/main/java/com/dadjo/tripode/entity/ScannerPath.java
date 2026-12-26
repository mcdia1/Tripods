package com.dadjo.tripode.entity;

import java.util.ArrayList;
import java.util.List;

/** A stack ordered by cable length, including the part outside the socket during deployment. */
public final class ScannerPath {
    public static final double LIMIT = 96, STEP = .25, FINE = .075, RETURN = .6;
    public static final int MAX_NODES = 2048;
    private static final double EPS = 1e-7;
    public record Node(double x, double y, double z, double length) {
        public Node towards(Node b, double u) {
            return new Node(x + (b.x - x) * u, y + (b.y - y) * u, z + (b.z - z) * u,
                length + (b.length - length) * u);
        }
    }
    @FunctionalInterface public interface Sweep { boolean clear(Node a, Node b); }

    private final List<Node> nodes = new ArrayList<>();

    public void start(double x, double y, double z) {
        nodes.clear();
        nodes.add(new Node(x, y, z, 0));
    }

    public void clear() { nodes.clear(); }
    public Node tip() { return nodes.getLast(); }
    public int size() { return nodes.size(); }
    public double length() { return nodes.isEmpty() ? 0 : tip().length; }
    public List<Node> snapshot() { return List.copyOf(nodes); }

    // Each call advances at most one sample. Binary clipping is on the entire swept volume.
    public boolean advance(double x, double y, double z, double speed, Sweep sweep) {
        double magnitude = Math.sqrt(x*x + y*y + z*z);
        if (nodes.isEmpty() || magnitude < EPS || !Double.isFinite(magnitude) || !(speed > 0)) return false;
        double d = Math.min(LIMIT - length(), Math.min(STEP, speed));
        if (d < EPS || size() >= MAX_NODES) return false;
        Node a = tip();
        Node b = new Node(a.x + x*d/magnitude, a.y + y*d/magnitude, a.z + z*d/magnitude, a.length + d);
        boolean clear = sweep.clear(a, b);
        if (!clear) {
            double low = 0, high = 1;
            for (int i = 0; i < 12; i++) {
                double mid = (low + high) * .5;
                if (sweep.clear(a, a.towards(b, mid))) low = mid;
                else high = mid;
            }
            if (low == 0) return false;
            b = a.towards(b, low);
        }
        if (size() > 1) {
            Node prev = nodes.get(size() - 2);
            double span = b.length - prev.length;
            if (span <= STEP + EPS) {
                Node projected = prev.towards(b, (a.length - prev.length) / span);
                if (Math.abs(projected.x - a.x) + Math.abs(projected.y - a.y) + Math.abs(projected.z - a.z) < EPS
                    && sweep.clear(prev, b)) nodes.removeLast();
            }
        }
        nodes.add(b);
        return clear;
    }

    /** Stop before a blocked segment. Never search for a spatially closer node. */
    public boolean retreat(double budget, Sweep sweep) {
        while (budget > EPS && size() > 1) {
            Node a = tip(), b = nodes.get(size() - 2);
            double d = a.length - b.length;
            boolean pop = d <= budget + EPS;
            Node next = pop ? b : a.towards(b, budget / d);
            if (!sweep.clear(a, next)) return false;
            if (pop) nodes.removeLast();
            else nodes.set(size() - 1, next);
            budget -= d;
        }
        return true;
    }

    public static double ease(double t) {
        double u = Math.clamp(t, 0, 1);
        return u*u*u*(10 + u*(-15 + 6*u));
    }
}
