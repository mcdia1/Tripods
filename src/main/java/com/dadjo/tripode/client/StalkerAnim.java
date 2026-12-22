package com.dadjo.tripode.client;

import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.stalker.StalkerEntity;
import com.dadjo.tripode.stalker.StalkerLamps;
import com.dadjo.tripode.stalker.StalkerMind;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

final class StalkerAnim {
    static final double S = 0.0625;
    static final Vec3[] HIPS = new Vec3[]{new Vec3(12.046, -2.675, 8.311), new Vec3(0.0, -1.7, -16.585), new Vec3(-12.046, -2.675, 8.311)};
    static final Vec3[] MASTS = new Vec3[]{new Vec3(1.4, 10.271, -4.5), new Vec3(-1.6, 10.06, -5.2)};
    static final double LEN_T = 20.0;
    static final double LEN_S = 50.0;
    static final double FOOT_R = 2.5;
    static final double STEP_OFF = 0.85;
    static final double STEP_TIME = 4.5;
    static final double STEP_LIFT = 0.7;
    final Vec3[] foot = new Vec3[3];
    final Vec3[] from = new Vec3[3];
    final Vec3[] to = new Vec3[3];
    final double[] stepAt = new double[]{-1.0, -1.0, -1.0};
    final double[] stepLen = new double[]{4.5, 4.5, 4.5};
    final double[] lift = new double[]{0.7, 0.7, 0.7};
    double pitch;
    double pitchV;
    double roll;
    double rollV;
    double rise;
    double riseV;
    final double[][] mast = new double[2][4];
    final Vec3[] aim = new Vec3[2];
    final Vec3[] aimV = new Vec3[2];
    final BeamLight[] light = new BeamLight[]{new BeamLight(0.2), new BeamLight(0.2)};
    double lastTime = -1.0;
    StalkerMind.State lastState;
    Vec3 lastShell;
    Vec3 lastShellV = Vec3.ZERO;
    double seenStrike = -1.0;
    double seenTwitch = -1.0;
    int strikeLeg = -1;
    Vec3 strikeAt;
    Vec3 shell;
    Vec3 fwd;
    Vec3 up;
    Vec3 left;
    final Vec3[] hip = new Vec3[3];
    final Vec3[] footNow = new Vec3[3];
    final Vec3[] knee = new Vec3[3];
    final Vec3[] outOf = new Vec3[3];
    final Vec3[] mastFoot = new Vec3[2];
    final Vec3[] mastUp = new Vec3[2];

    private static double smooth(double a, double b, double x) {
        double k = Mth.clamp((x - a) / (b - a), 0.0, 1.0);
        return k * k * (3.0 - 2.0 * k);
    }

    private static double hash(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 2147483647) / 2.147483647E9;
    }

    void update(StalkerEntity e, float pt) {
        Vec3 o = e.getPosition(pt);
        double time = e.tickCount + pt;
        double dt = this.lastTime < 0.0 ? 1.0 : Mth.clamp(time - this.lastTime, 0.0, 3.0);
        this.lastTime = time;
        StalkerMind.State state = e.state();
        double st = e.stateTime(pt);
        float yaw = Mth.rotLerp(pt, e.yBodyRotO, e.yBodyRot) * (float) (Math.PI / 180.0);
        Vec3 f0 = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        Vec3 u0 = new Vec3(0.0, 1.0, 0.0);
        Vec3 l0 = new Vec3(f0.z, 0.0, -f0.x);
        Vec3 vel = new Vec3(e.getX() - e.xo, 0.0, e.getZ() - e.zo);
        double speed = vel.length();
        boolean rushing = state == StalkerMind.State.CHARGE;
        Level level = e.level();
        RandomSource rnd = level.random;
        if (state != this.lastState) {
            if ((state == StalkerMind.State.STAGGER || state == StalkerMind.State.KO) && this.lastState == StalkerMind.State.CHARGE) {
                Vec3 dm = e.getDeltaMovement();
                double back = -dm.dot(f0);
                double side = dm.dot(l0);
                this.pitchV = this.pitchV + (0.2 - 0.9 * Math.max(0.0, back));
                this.rollV -= 1.4 * side;
                this.riseV = this.riseV - (0.04 + 0.1 * Math.max(0.0, back));
                Vec3 face = o.add(0.0, 2.0, 0.0).add(f0.scale(0.9));

                for (int k = 0; k < 18; k++) {
                    level.addParticle(
                        ParticleTypes.ELECTRIC_SPARK,
                        face.x,
                        face.y,
                        face.z,
                        (rnd.nextDouble() - 0.5) * 0.5 + f0.x * -0.2,
                        rnd.nextDouble() * 0.35,
                        (rnd.nextDouble() - 0.5) * 0.5 + f0.z * -0.2
                    );
                }

                for (int k = 0; k < 6; k++) {
                    level.addParticle(
                        ParticleTypes.CRIT, face.x, face.y, face.z, (rnd.nextDouble() - 0.5) * 0.6, rnd.nextDouble() * 0.3, (rnd.nextDouble() - 0.5) * 0.6
                    );
                }
            }

            if (state == StalkerMind.State.SPOT) {
                this.riseV += 0.05;
            }

            if (state == StalkerMind.State.REBOOT && this.lastState == StalkerMind.State.WRECK) {
                this.riseV += 0.09;
                BlockState under = level.getBlockState(BlockPos.containing(o.x, o.y - 0.5, o.z));
                if (!under.isAir()) {
                    for (int k = 0; k < 40; k++) {
                        level.addParticle(
                            new BlockParticleOption(ParticleTypes.BLOCK, under),
                            o.x + (rnd.nextDouble() - 0.5) * 2.4,
                            o.y + 0.2,
                            o.z + (rnd.nextDouble() - 0.5) * 2.4,
                            (rnd.nextDouble() - 0.5) * 0.4,
                            0.2 + rnd.nextDouble() * 0.4,
                            (rnd.nextDouble() - 0.5) * 0.4
                        );
                    }
                }

                for (int k = 0; k < 14; k++) {
                    level.addParticle(
                        ParticleTypes.ELECTRIC_SPARK,
                        o.x + (rnd.nextDouble() - 0.5),
                        o.y + 0.8,
                        o.z + (rnd.nextDouble() - 0.5),
                        (rnd.nextDouble() - 0.5) * 0.4,
                        rnd.nextDouble() * 0.3,
                        (rnd.nextDouble() - 0.5) * 0.4
                    );
                }
            }

            if (state == StalkerMind.State.CHARGE) {
                this.pitchV += 0.14;
            }

            this.lastState = state;
        }

        if (e.twitchedAt >= 0.0 && e.twitchedAt != this.seenTwitch) {
            this.seenTwitch = e.twitchedAt;
            this.rollV = this.rollV + (rnd.nextBoolean() ? 1 : -1) * 0.14;
            this.pitchV = this.pitchV + (rnd.nextDouble() - 0.5) * 0.1;

            for (int k = 0; k < 2; k++) {
                if (this.aimV[k] != null) {
                    this.aimV[k] = this.aimV[k].add(l0.scale((rnd.nextDouble() - 0.5) * 0.3)).add(0.0, (rnd.nextDouble() - 0.5) * 0.15, 0.0);
                }
            }
        }

        double strikeT = e.struckAt >= 0.0 ? (float)level.getGameTime() + pt - e.struckAt : 1.0E9;
        if (e.struckAt >= 0.0 && e.struckAt != this.seenStrike) {
            this.seenStrike = e.struckAt;
            Vec3 look = e.getViewVector(pt);
            double best = -2.0;

            for (int i : new int[]{0, 2}) {
                Vec3 out = l0.scale(HIPS[i].x).add(f0.scale(HIPS[i].z)).normalize();
                double d = out.dot(look);
                if (d > best) {
                    best = d;
                    this.strikeLeg = i;
                }
            }

            Vec3 flat = new Vec3(look.x, 0.0, look.z);
            flat = flat.lengthSqr() < 1.0E-6 ? f0 : flat.normalize();
            this.strikeAt = ground(e, o.add(flat.scale(2.3)));
        }

        boolean striking = strikeT < 13.0 && this.strikeLeg >= 0;
        double tPitch = Math.min(rushing ? 0.3 : 0.2, speed * 1.1);
        double tRoll = 0.0;
        double tRise = 0.0;
        double[] splay = new double[3];
        switch (state) {
            case PATROL:
                tRise = 0.02 * Math.sin(time * 0.11);
                tRoll += 0.03 * Math.sin(time * 0.07 + e.getId());
                break;
            case SPOT:
                tRise = 0.24 + 0.012 * Math.sin(time * 4.1);
                tPitch = -0.22 + 0.01 * Math.sin(time * 5.3);
                break;
            case FLASH:
                tRise = -0.3;
                tPitch = 0.1;

                for (int ix = 0; ix < 3; ix++) {
                    splay[ix] = 0.12;
                }
                break;
            case CHARGE:
                tRise = -0.16;
                tPitch = 0.28;
                tRoll = 0.08 * Math.sin(time * 0.95);
                break;
            case STAGGER:
                double fade = Math.exp(-st / 18.0);
                tRise = -0.1;
                tRoll = 0.22 * Math.sin(st * 0.65) * fade;
                tPitch = -0.12 * fade + 0.08 * Math.sin(st * 0.9) * fade;
                break;
            case KO:
                int first = (e.getId() & 1) == 0 ? 0 : 2;
                int[] order = new int[]{first, 1, 2 - first};
                double gone = 0.0;

                for (int n = 0; n < 3; n++) {
                    splay[order[n]] = 0.42 * smooth(n * 4, n * 4 + 5, st);
                    gone += splay[order[n]] / 0.42;
                }

                tRise = -0.32 * gone;
                double side = (e.getId() & 1) == 0 ? 1.0 : -1.0;
                tRoll = 0.38 * side * smooth(2.0, 12.0, st);
                tPitch = 0.18 * smooth(5.0, 14.0, st);
                int beat = (int)(st / 30.0);
                if (st > 20.0 && st % 30.0 < dt && hash(e.getId(), beat) < 0.6) {
                    this.rollV = this.rollV + (hash(beat, e.getId()) - 0.5) * 0.12;
                    this.riseV += 0.03;
                }

                Vec3 c = o.add(0.0, 1.2, 0.0);
                if (st < 22.0 && rnd.nextFloat() < 0.35) {
                    level.addParticle(
                        ParticleTypes.ELECTRIC_SPARK,
                        c.x + (rnd.nextDouble() - 0.5) * 1.2,
                        c.y + rnd.nextDouble() * 0.5,
                        c.z + (rnd.nextDouble() - 0.5) * 1.2,
                        (rnd.nextDouble() - 0.5) * 0.3,
                        rnd.nextDouble() * 0.2,
                        (rnd.nextDouble() - 0.5) * 0.3
                    );
                }

                if (rnd.nextFloat() < 0.06) {
                    level.addParticle(
                        ParticleTypes.SMOKE, c.x + (rnd.nextDouble() - 0.5) * 0.8, c.y + 0.4, c.z + (rnd.nextDouble() - 0.5) * 0.8, 0.0, 0.03, 0.0
                    );
                }
                break;
            case REBOOT:
                double legsDown = 0.0;

                for (int ix = 0; ix < 3; ix++) {
                    double a = 4 + ix * 5;
                    double up = smooth(a, a + 2.5, st);
                    if (st >= a + 2.5 && st - dt < a + 2.5) {
                        this.riseV += 0.045;
                    }

                    splay[ix] = 0.42 * (1.0 - up);
                    legsDown += 1.0 - up;
                }

                tRise = -0.32 * legsDown;
                tRoll = 0.38 * ((e.getId() & 1) == 0 ? 1 : -1) * (1.0 - smooth(4.0, 16.0, st))
                    + 0.12 * Math.sin(st * 1.9) * smooth(24.0, 27.0, st) * (1.0 - smooth(30.0, 38.0, st));
                break;
            case RECOIL:
                tRise = 0.05;
                tPitch = -0.14;
                break;
            case WRECK:
                double sidex = (e.getId() & 1) == 0 ? 1.0 : -1.0;

                for (int ix = 0; ix < 3; ix++) {
                    splay[ix] = 0.45 + 0.3 * hash(e.getId(), ix);
                }

                splay[Math.floorMod(e.getId(), 3)] = 1.0;
                tRise = -1.85;
                tRoll = 0.5 * sidex;
                tPitch = 0.3 + 0.15 * hash(e.getId(), 7);
                Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
                if (cam.distanceToSqr(o) < 196.0 && rnd.nextFloat() < 0.012) {
                    Vec3 cx = o.add(0.0, 0.6, 0.0);

                    for (int kx = 0; kx < 5; kx++) {
                        level.addParticle(
                            ParticleTypes.ELECTRIC_SPARK,
                            cx.x + (rnd.nextDouble() - 0.5) * 0.8,
                            cx.y + rnd.nextDouble() * 0.3,
                            cx.z + (rnd.nextDouble() - 0.5) * 0.8,
                            (rnd.nextDouble() - 0.5) * 0.2,
                            rnd.nextDouble() * 0.15,
                            (rnd.nextDouble() - 0.5) * 0.2
                        );
                    }

                    level.playLocalSound(cx.x, cx.y, cx.z, (SoundEvent)Tripode.CLICK.get(), SoundSource.HOSTILE, 0.25F, 0.8F + rnd.nextFloat() * 0.3F, false);
                }
        }

        if (striking) {
            tPitch = strikeT < 4.0 ? -0.28 : 0.38 * (1.0 - smooth(6.0, 12.0, strikeT));
            tRise = strikeT < 4.0 ? 0.12 : -0.1;
            if (strikeT >= 4.0 && strikeT - dt < 4.0) {
                this.pitchV += 0.18;
            }
        }

        for (int ix = 0; ix < 3; ix++) {
            if (!(this.stepAt[ix] < 0.0)) {
                double kx = Mth.clamp((time - this.stepAt[ix]) / this.stepLen[ix], 0.0, 1.0);
                double s = Math.sin(Math.PI * kx);
                Vec3 h = HIPS[ix];
                double sidex = h.x / 12.0;
                double fore = h.z / 16.6;
                tRoll += 0.065 * s * sidex;
                tPitch += 0.05 * s * fore;
                tRise -= 0.035 * s;
            }
        }

        double kB = 0.26;
        double cB = state == StalkerMind.State.KO ? 0.55 : 0.33;

        for (double left = dt; left > 1.0E-6; left -= 0.25) {
            double h = Math.min(0.25, left);
            this.pitchV = this.pitchV + (kB * (tPitch - this.pitch) - cB * this.pitchV) * h;
            this.rollV = this.rollV + (kB * (tRoll - this.roll) - cB * this.rollV) * h;
            this.riseV = this.riseV + (kB * (tRise - this.rise) - cB * this.riseV) * h;
            this.pitch = this.pitch + this.pitchV * h;
            this.roll = this.roll + this.rollV * h;
            this.rise = this.rise + this.riseV * h;
        }

        this.pitch = Mth.clamp(this.pitch, -0.7, 0.7);
        this.roll = Mth.clamp(this.roll, -0.6, 0.6);
        this.rise = Mth.clamp(this.rise, -1.95, 0.6);
        double breathe = 0.035 * Math.sin(time * 0.11);
        this.shell = o.add(0.0, 2.0 + this.rise + breathe, 0.0);
        Vec3 f1 = f0.scale(Math.cos(this.pitch)).add(0.0, -Math.sin(this.pitch), 0.0);
        Vec3 u1 = u0.scale(Math.cos(this.pitch)).add(f0.scale(Math.sin(this.pitch)));
        Vec3 l1 = u1.cross(f1).normalize();
        this.up = u1.scale(Math.cos(this.roll)).add(l1.scale(Math.sin(this.roll))).normalize();
        this.fwd = f1.normalize();
        this.left = this.up.cross(this.fwd).normalize();
        double stepOff = rushing ? 1.15 : 0.85;
        boolean down = state == StalkerMind.State.KO || state == StalkerMind.State.WRECK || state == StalkerMind.State.REBOOT && st < 20.0;
        Vec3[] want = new Vec3[3];

        for (int ixx = 0; ixx < 3; ixx++) {
            Vec3 h = HIPS[ixx];
            Vec3 out = l0.scale(h.x).add(f0.scale(h.z)).normalize();
            this.outOf[ixx] = out;
            double reach = 2.5 * (1.0 + splay[ixx]);
            want[ixx] = ground(e, o.add(out.scale(reach)).add(vel.scale((rushing ? 3.0 : 4.5) * 1.6)));
            if (state == StalkerMind.State.WRECK) {
                want[ixx] = want[ixx].subtract(0.0, 0.55, 0.0);
            }

            if (this.foot[ixx] == null) {
                this.foot[ixx] = want[ixx];
            }
        }

        int busy = 0;

        for (int ixx = 0; ixx < 3; ixx++) {
            if (!(this.stepAt[ixx] < 0.0)) {
                if ((time - this.stepAt[ixx]) / this.stepLen[ixx] >= 1.0) {
                    this.foot[ixx] = this.to[ixx];
                    this.stepAt[ixx] = -1.0;
                    this.planted(e, ixx, rushing, state);
                } else {
                    busy++;
                }
            }
        }

        if (down) {
            for (int ixxx = 0; ixxx < 3; ixxx++) {
                this.stepAt[ixxx] = -1.0;
                this.foot[ixxx] = this.foot[ixxx].lerp(want[ixxx], Mth.clamp(0.2 * dt, 0.0, 1.0));
            }
        } else if (busy < (rushing && speed > 0.2 ? 2 : 1)) {
            int worst = -1;
            double most = stepOff;

            for (int ixxx = 0; ixxx < 3; ixxx++) {
                if (!(this.stepAt[ixxx] >= 0.0) && (!striking || ixxx != this.strikeLeg)) {
                    double off = this.foot[ixxx].distanceTo(want[ixxx]);
                    if (state == StalkerMind.State.PATROL && off > 0.25 && hash(e.getId() + ixxx, (int)(time / 23.0)) > 0.985) {
                        off = stepOff + 0.01;
                    }

                    if (off > most) {
                        most = off;
                        worst = ixxx;
                    }
                }
            }

            if (worst >= 0) {
                boolean drags = state == StalkerMind.State.PATROL && worst == 1;
                this.from[worst] = this.foot[worst];
                this.to[worst] = want[worst];
                this.stepAt[worst] = time;
                this.stepLen[worst] = rushing
                    ? 3.0
                    : (state == StalkerMind.State.STAGGER ? 2.6 : (drags ? 8.1 : 4.5 * (0.85 + 0.3 * hash(e.getId(), (int)time))));
                this.lift[worst] = rushing ? 0.875 : (state == StalkerMind.State.STAGGER ? 0.35 : (drags ? 0.21 : 0.7));
            }
        }

        for (int ixxxx = 0; ixxxx < 3; ixxxx++) {
            if (this.foot[ixxxx].distanceTo(want[ixxxx]) > 6.0) {
                this.foot[ixxxx] = want[ixxxx];
                this.stepAt[ixxxx] = -1.0;
            }
        }

        for (int ixxxxx = 0; ixxxxx < 3; ixxxxx++) {
            Vec3 hx = HIPS[ixxxxx];
            this.hip[ixxxxx] = this.shell.add(this.left.scale(hx.x * 0.0625)).add(this.up.scale(hx.y * 0.0625)).add(this.fwd.scale(hx.z * 0.0625));
            Vec3 f = this.foot[ixxxxx];
            if (this.stepAt[ixxxxx] >= 0.0) {
                f = this.swing(ixxxxx, time, this.outOf[ixxxxx]);
            }

            if (striking && ixxxxx == this.strikeLeg) {
                f = this.strikePose(ixxxxx, strikeT, this.foot[ixxxxx]);
            }

            this.footNow[ixxxxx] = f;
            this.knee[ixxxxx] = knee(this.hip[ixxxxx], f, new Vec3(this.hip[ixxxxx].x - this.shell.x, 0.0, this.hip[ixxxxx].z - this.shell.z).normalize());
        }

        Vec3 shellV = this.lastShell == null ? Vec3.ZERO : this.shell.subtract(this.lastShell).scale(1.0 / Math.max(0.05, dt));
        Vec3 acc = shellV.subtract(this.lastShellV).scale(1.0 / Math.max(0.05, dt));
        this.lastShell = this.shell;
        this.lastShellV = shellV;
        double ax = Mth.clamp(acc.dot(this.fwd), -0.6, 0.6);
        double az = Mth.clamp(acc.dot(this.left), -0.6, 0.6);

        for (int kx = 0; kx < 2; kx++) {
            double[] m = this.mast[kx];
            double whip = kx == 0 ? 0.55 : 0.75;

            for (double l = dt; l > 1.0E-6; l -= 0.25) {
                double hxx = Math.min(0.25, l);
                m[1] += (-whip * m[0] - 0.12 * m[1] - ax * 2.2 - this.pitchV * 0.9) * hxx;
                m[3] += (-whip * m[2] - 0.12 * m[3] - az * 2.2 - this.rollV * 0.9) * hxx;
                m[0] = Mth.clamp(m[0] + m[1] * hxx, -0.7, 0.7);
                m[2] = Mth.clamp(m[2] + m[3] * hxx, -0.7, 0.7);
            }

            double idle = state != StalkerMind.State.KO && state != StalkerMind.State.WRECK ? 0.03 * Math.sin(time * (0.21 + kx * 0.07) + kx) : 0.0;
            this.mastFoot[kx] = this.shell
                .add(this.left.scale(MASTS[kx].x * 0.0625))
                .add(this.up.scale(MASTS[kx].y * 0.0625))
                .add(this.fwd.scale(MASTS[kx].z * 0.0625));
            this.mastUp[kx] = this.up.add(this.fwd.scale(m[0] + idle)).add(this.left.scale(m[2])).normalize();
        }

        Vec3 look = e.getViewVector(pt);

        for (int kx = 0; kx < 2; kx++) {
            Vec3 w = StalkerLamps.want(kx, look, this.fwd, this.up, this.left);
            double kS;
            double cS;
            switch (state) {
                case SPOT:
                case FLASH:
                case CHARGE:
                    kS = 0.32;
                    cS = 0.5;
                    break;
                case STAGGER:
                case RECOIL:
                default:
                    w = w.add(this.left.scale(0.04 * Math.sin(time * 0.9 + kx * 2))).add(this.up.scale(0.03 * Math.sin(time * 1.3 + kx))).normalize();
                    kS = 0.07;
                    cS = 0.3;
                    break;
                case KO:
                case WRECK:
                    w = this.fwd.scale(0.35).subtract(this.up).normalize();
                    kS = 0.05;
                    cS = 0.25;
                    break;
                case REBOOT:
                    w = w.add(this.left.scale(0.3 * Math.sin(st * 0.4 + kx))).normalize();
                    kS = 0.12;
                    cS = 0.35;
            }

            if (this.aim[kx] == null) {
                this.aim[kx] = w;
                this.aimV[kx] = Vec3.ZERO;
            }

            for (double l = dt; l > 1.0E-6; l -= 0.25) {
                double hxx = Math.min(0.25, l);
                this.aimV[kx] = this.aimV[kx].add(w.subtract(this.aim[kx]).scale(kS * hxx)).subtract(this.aimV[kx].scale(cS * hxx));
                this.aim[kx] = this.aim[kx].add(this.aimV[kx].scale(hxx)).normalize();
            }
        }
    }

    private Vec3 swing(int i, double time, Vec3 out) {
        double k = Mth.clamp((time - this.stepAt[i]) / this.stepLen[i], 0.0, 1.0);
        double across = smooth(0.05, 0.8, k);
        double height = k < 0.82 ? Math.pow(Math.sin(Math.PI * k / 0.82), 0.75) * this.lift[i] : -0.08 * Math.sin(Math.PI * (k - 0.82) / 0.18);
        return this.from[i].lerp(this.to[i], across).add(0.0, height, 0.0).add(out.scale(0.22 * Math.sin(Math.PI * k)));
    }

    private Vec3 strikePose(int i, double t, Vec3 rest) {
        Vec3 high = this.hip[i].add(this.fwd.scale(0.5)).add(0.0, 0.85, 0.0).add(this.outOf[i].scale(0.4));
        if (t < 4.0) {
            return rest.lerp(high, smooth(0.0, 4.0, t));
        } else if (t < 5.5) {
            return high.lerp(this.strikeAt.add(0.0, -0.12, 0.0), smooth(4.0, 5.5, t));
        } else {
            return t < 8.0
                ? this.strikeAt.add(0.0, -0.12, 0.0)
                : this.strikeAt.lerp(rest, smooth(8.0, 13.0, t)).add(0.0, 0.5 * Math.sin(Math.PI * smooth(8.0, 13.0, t)), 0.0);
        }
    }

    private void planted(StalkerEntity e, int i, boolean rushing, StalkerMind.State state) {
        this.riseV -= rushing ? 0.03 : 0.012;
        Level level = e.level();
        Vec3 p = this.to[i];
        if (rushing) {
            BlockState under = level.getBlockState(BlockPos.containing(p.x, p.y - 0.1, p.z));
            if (!under.isAir()) {
                for (int k = 0; k < 6; k++) {
                    level.addParticle(
                        new BlockParticleOption(ParticleTypes.BLOCK, under),
                        p.x,
                        p.y + 0.05,
                        p.z,
                        (level.random.nextDouble() - 0.5) * 0.25,
                        level.random.nextDouble() * 0.25,
                        (level.random.nextDouble() - 0.5) * 0.25
                    );
                }
            }
        }

        level.playLocalSound(
            p.x,
            p.y,
            p.z,
            (SoundEvent)Tripode.STALKER_STEP.get(),
            SoundSource.HOSTILE,
            rushing ? 0.75F : (state == StalkerMind.State.PATROL ? 0.35F : 0.5F),
            (rushing ? 1.1F : 0.92F) + level.random.nextFloat() * 0.16F,
            false
        );
    }

    static Vec3 ground(StalkerEntity e, Vec3 p) {
        Vec3 from = p.add(0.0, 2.5, 0.0);
        Vec3 to = p.add(0.0, -4.0, 0.0);
        BlockHitResult hit = e.level().clip(new ClipContext(from, to, Block.COLLIDER, Fluid.NONE, e));
        return hit.getType() == Type.BLOCK ? hit.getLocation() : new Vec3(p.x, e.getY(), p.z);
    }

    static Vec3 knee(Vec3 hip, Vec3 foot, Vec3 out) {
        double a = 1.25;
        double b = 3.125;
        Vec3 d = foot.subtract(hip);
        double dl = Math.max(0.001, Math.min(d.length(), a + b - 0.001));
        Vec3 along = d.normalize();
        double x = (a * a - b * b + dl * dl) / (2.0 * dl);
        double h = Math.sqrt(Math.max(0.0, a * a - x * x));
        Vec3 bend = new Vec3(0.0, 1.0, 0.0).add(out.scale(0.25));
        bend = bend.subtract(along.scale(bend.dot(along))).normalize();
        return hip.add(along.scale(x)).add(bend.scale(h));
    }
}
