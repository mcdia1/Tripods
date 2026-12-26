package com.dadjo.tripode.entity;

import static com.dadjo.tripode.entity.ScannerState.*;
import com.dadjo.tripode.entity.ScannerPath.Node;
import java.util.List;
import java.util.Random;

/** Deterministic path, cancellation and occlusion checks. No Minecraft bootstrapping. */
public final class ScannerCheck {
    private static final ScannerPath.Sweep OPEN = (a, b) -> true;
    private static int checks;
    private static double deviation;

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("Scanner check " + (checks + 1));
        checks++;
    }

    private static Node sample(List<Node> points, double length) {
        for (int i = 1; i < points.size(); i++) {
            Node b = points.get(i);
            if (length <= b.length()) {
                Node a = points.get(i - 1);
                return a.towards(b, (length - a.length()) / (b.length() - a.length()));
            }
        }
        return points.getLast();
    }

    private static void compare(Node a, Node b) {
        double error = Math.hypot(Math.hypot(a.x() - b.x(), a.y() - b.y()), a.z() - b.z());
        deviation = Math.max(deviation, error);
        check(error < 1e-6);
    }

    public static void main(String[] args) {
        check(BRAKING.cancel() == IDLE);
        check(CROUCHING.cancel() == STANDING);
        check(DEPLOYING.cancel() == RETRACTING && ACTIVE.cancel() == RETRACTING);
        for (ScannerState phase : List.of(IDLE, RETRACTING, FOLDING, STANDING, EMERGENCY)) check(phase.cancel() == phase);
        for (int i = 1; i <= 70; i++) {
            double a = ScannerPath.ease((i - 1) / 70.0), b = ScannerPath.ease(i / 70.0);
            check(a <= b && a >= 0 && b <= 1 && (b - a) * 32 < 1);
            check(Math.abs(1 - b - ScannerPath.ease(1 - i / 70.0)) < 1e-12);
        }
        ScannerPath path = new ScannerPath();
        path.start(0, 0, 0);
        check(!path.advance(0, 0, 0, .25, OPEN) && path.size() == 1);
        check(!path.advance(Double.NaN, 1, 0, .25, OPEN) && path.size() == 1);
        for (int i = 0; i < 40; i++) check(path.advance(0, -1, 0, .25, OPEN));
        check(path.length() == 10 && path.tip().y() == -10);
        for (int i = 0; i < 344; i++) check(path.advance(1, 0, 0, 4, OPEN));
        check(path.length() == 96 && !path.advance(1, 0, 0, .25, OPEN));
        for (int i = 0; i < 160; i++) check(path.retreat(.6, OPEN));
        check(path.size() == 1 && path.length() == 0);
        check(!path.advance(1, 0, 0, .25, (a, b) -> b.x() <= .14));
        check(Math.abs(path.tip().x() - .14) < .0001);
        Node stopped = path.tip();
        for (int i = 0; i < 100; i++) check(!path.retreat(.6, (a, b) -> false) && stopped == path.tip());
        check(path.retreat(.6, OPEN) && path.length() == 0);

        // Cross the origin on a different branch. Reverse to the corner before taking a new branch.
        for (int[] dir : new int[][]{{1,0},{0,1},{-1,0},{0,-1}})
            for (int i = 0; i < 8; i++) path.advance(dir[0], 0, dir[1], .25, OPEN);
        check(path.length() == 8 && path.tip().x() == 0 && path.tip().z() == 0);
        check(path.retreat(2.2, OPEN) && Math.abs(path.tip().x() - .2) < 1e-8);
        check(path.advance(0, 1, 0, .075, OPEN) && Math.abs(path.length() - 5.875) < 1e-8);
        check(path.tip().y() == .075 && path.tip().z() == 2);

        Random random = new Random(566);
        for (int run = 0; run < 24; run++) {
            path.start(-14.5, 92, 24000.125);
            while (path.length() < 96 - 1e-7) {
                check(path.advance(random.nextGaussian(), random.nextGaussian(), random.nextGaussian(),
                    random.nextBoolean() ? .25 : .075, OPEN));
            }
            List<Node> original = path.snapshot();
            while (path.size() > 1) {
                check(path.retreat(random.nextBoolean() ? .075 : .6, (a,b) -> {
                    compare(b, sample(original, b.length()));
                    return true;
                }));
                compare(path.tip(), sample(original, path.length()));
            }
            check(path.length() == 0);
        }
        System.out.printf(java.util.Locale.ROOT, "%d scanner checks, max reverse error %.12g blocks%n", checks, deviation);
    }
}
