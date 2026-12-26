package com.dadjo.tripode.entity;

import com.dadjo.tripode.Ids;
import com.dadjo.tripode.Tripode;
import com.dadjo.tripode.anim.TripodRig;
import com.dadjo.tripode.crawler.Aloft;
import com.dadjo.tripode.crawler.CrawlerEntity;
import com.dadjo.tripode.item.TripodController;
import com.dadjo.tripode.net.FarTripod;
import com.dadjo.tripode.net.PilotCommand;
import com.dadjo.tripode.net.PilotInput;
import com.dadjo.tripode.vision.Vision;
import com.dadjo.tripode.weed.WeedHooks;
import com.dadjo.tripode.world.Invasion;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

public class TripodEntity extends Monster {
    public static final float SCALE = 1.6F;
    public static final double STAND = 96.0;
    public static final double HULL_OFFSET = 6.4;
    public static final double HIP_RADIUS = 8.0;
    public static final double HIP_DROP = 9.6;
    public static final double FOOT_RADIUS = 50.0;
    public static final double[] LEG_ANGLES = new double[]{60.0, 180.0, -60.0};
    public static final int STEP_TICKS = 46;
    public static final double WALK_SPEED = 0.16;
    public static final double RUN_SPEED = 0.3306;
    private static final int RUN_STEP_TICKS = 26;
    private static final double RUN_EXTRA_LEAD_TICKS = 20.0;
    private static final double RUN_EXTRA_LEAD = 8.0;
    private static final double LEAD_TIME = 2.5;
    private static final double MAX_LEAD = 16.0;
    private static final double STEP_DIST = 16.0;
    private static final double FAR_BEHIND = 42.0;
    static final double TURN_RATE = Math.toRadians(16.0) / 20.0;
    private static final double MAX_HEIGHT = 104.0;
    private static final double CLEARANCE = 22.0;
    private static final int HORN_EVERY = 1400;
    private static final double HORN_RANGE = 800.0;
    private static final EntityDataAccessor<Vector3f>[] DATA_FOOT = new EntityDataAccessor[]{
        SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3),
        SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3),
        SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3)
    };
    private static final EntityDataAccessor<Vector3f> DATA_LOOK = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Vector3f> DATA_SPOT = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> DATA_SHARED_READY = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_LEFT_READY = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_RIGHT_READY = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer>[] DATA_RAY_START = new EntityDataAccessor[]{
        SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT), SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT)
    };
    private static final EntityDataAccessor<Vector3f>[] DATA_RAY_AIM = new EntityDataAccessor[]{
        SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3),
        SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3)
    };
    public final HeatRay heatRay = new HeatRay(this);
    private static final EntityDataAccessor<Float>[] DATA_BEND = new EntityDataAccessor[]{
        SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.FLOAT),
        SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.FLOAT),
        SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.FLOAT)
    };
    private static final EntityDataAccessor<Byte> DATA_RAISED = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> DATA_SENT = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_SHOTS = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> DATA_SWING = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> DATA_STEP_TICKS = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    public TripodRig rig;
    public Vec3 orderedSpot;
    public double orderedPace = 1.0;
    public boolean quiet;
    private static final EntityDataAccessor<Integer> DATA_PILOT = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    public final ManualScanner scanner = new ManualScanner(this);
    private final PilotSystems systems = new PilotSystems(this);
    private LivingEntity priority;
    private long priorityUntil;
    private static final EntityDataAccessor<Boolean> DATA_LAMPS = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_SHIELD = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_HELD = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Component> DATA_MARK = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.COMPONENT);
    private static final EntityDataAccessor<Vector3f> DATA_MARK_AT = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> DATA_UNIT_A = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_UNIT_B = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_UNIT_C = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private ServerPlayer pilot;
    private static final EntityDataAccessor<Integer> DATA_SESSION = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_LIFT = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_RIDER = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_LIFT_AT = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> DATA_PAD = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3);
    public final TripodLift lift = new TripodLift(this);
    private Vec3 pilotLook;
    private byte direction, turn;
    private int lastInput, sequence;
    private long nextHornInput;
    public static final int PILOT_CRAWLERS = 3;
    private static final int PILOT_POD_AIM = 40;
    private static final int PILOT_POD_AFTER = 35;
    private int pilotPodT = -1;
    private Vec3 pilotPodAt;
    private final Vec3[] planted = new Vec3[3];
    private final Vec3[] target = new Vec3[3];
    private boolean placed;
    private int swing = -1;
    private int swingT;
    private int swingTicks = 46;
    private int steps;
    private double speedNow;
    private double steerAngle;
    private int nextHorn = 200;
    private int steerCheck;
    private Vec3 motion = Vec3.ZERO;
    private final ArrayDeque<BlockPos> forced = new ArrayDeque<>();
    private final Set<Long> queued = new HashSet<>();
    private final double[] bend = new double[3];
    private int raised = -1;
    private long order;
    private TripodControl control = new TripodControl(false, null, "");
    public TripodBrain brain = new TripodBrain(this);
    public boolean invader;
    private boolean sawNight;
    public long leaveAt;
    public long cameAt = -1L;
    private static final long STAY_CAP = 144000L;
    private double swingLift;
    private final TripodPart[] parts;
    private int shieldFrom;
    private static final int BOXES_PER_LINK = 2;
    private static final double[][] TRIPOD_HULL = new double[][]{{0.0, 7.5, 18.0, 10.0, 8.0}, {0.0, 21.0, -4.0, 30.0, 16.0}};
    private final Vec3[] partJoints = new Vec3[11];
    private Vec3 lampAim;
    public static final boolean FILM_HULL = Boolean.getBoolean("tripode.film") || "film".equals(System.getProperty("tripode.variant"));
    public static final double LAMP_Y = FILM_HULL ? 7.0 : 4.8;
    public static final double LAMP_Z = FILM_HULL ? 15.6 : 13.4;
    public static final Vec3 HEAD_PIVOT = new Vec3(0.0, 9.0, -0.5);
    public static final double HEAD_YAW = 40.0;
    public static final double HEAD_DOWN = 22.0;
    public static final double HEAD_UP = 14.0;
    public static final Vec3 LAMP_REST = new Vec3(0.0, -0.6131, 0.79);
    public static final double GRAB_REACHED = 3.0;
    public static final double GRAB_COILED = 4.0;
    public static final double GRAB_LIFTED = 10.0;
    public static final double GRAB_GONE = 11.0;
    public static final ResourceKey<DamageType> TAKEN = ResourceKey.create(Registries.DAMAGE_TYPE, Ids.of("tripode", "taken"));
    private static final EntityDataAccessor<Integer> DATA_GRAB = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_GRAB_AT = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> DATA_SHIELD_HIT = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> DATA_SHIELD_HITS = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer>[] DATA_HUNT_ID = new EntityDataAccessor[]{
        SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT),
        SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT),
        SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT),
        SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT)
    };
    private static final EntityDataAccessor<Integer>[] DATA_HUNT_AT = new EntityDataAccessor[]{
        SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT),
        SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT),
        SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT),
        SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT)
    };
    private static final EntityDataAccessor<Integer> DATA_FEED_ID = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_FEED_AT = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    public static final int SCAN_ARM = 8;
    public static final int SCAN_ARMED = 42;
    public static final int SCAN_RAISE = 46;
    public static final int SCAN_END = 104;
    public static final int SCAN_MERGE = 120;
    public static final int SCAN_FOLD = 144;
    public static final int SCAN_DONE = 168;
    public static final double SCAN_RANGE = 160.0;
    public static final int SCAN_EVERY = 2400;
    public static final float SCAN_CHANCE = 0.04F;
    public static final int SCAN_KNOWS = 400;
    private static final EntityDataAccessor<Integer> DATA_SCAN_ID = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_SCAN_AT = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private int nextScanAt;
    public int scansBegun;
    public int scansDone;
    private Vec3 sceneShot;
    private int sceneShotAt;
    private static final EntityDataAccessor<Integer> DATA_MIST_AT = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_SHIELD_DOWN = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_DYING_AT = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_FALL = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.FLOAT);
    private boolean wreckSearched;
    private static final EntityDataAccessor<Integer> DATA_CAGE_BROKEN = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    public final Harvest harvest = new Harvest(this);
    private static final EntityDataAccessor<Boolean> DATA_ALARM = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_DEPLOYING = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_AWAKE = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_AWAKE_AT = SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    public static final int DEPLOY_LEG_EVERY = 75;
    public static final int DEPLOY_STEP = 70;
    public static final int DEPLOY_RISE_AT = 260;
    public static final int DEPLOY_RISE = 240;
    public static final int DEPLOY_WAKE = 520;
    public static final int DEPLOY_DONE = 600;
    public static final double DEPLOY_LIFT = 34.0;
    private static final double DEPLOY_FOOT_OUT = 36.0;
    private boolean deploying;
    private int deployT;
    private Vec3 deployBottom;
    private double deployGround;
    public static final int EMERGE = 260;
    public static final double EMERGE_DEPTH = 40.0;
    public static final double EMERGE_SIT = 8.0;
    public static final double EMERGE_HOLE = 21.0;
    public static final double EMERGE_SHAFT = 13.0;
    private double emergeFrom;
    private int clearedY;
    private boolean brokeThrough;
    private boolean ghost;
    public static final double FIRST_LIFT = -1.0;
    private boolean stomping;
    private int pressed = -1;
    private int pressedTill;
    private static final int PRESS = 24;
    private static final double STOMP_HIT = 3.0;
    private static final double STOMP_THROWN = 8.0;
    private static final double STOMP_RADIUS = 4.5;
    private static final double STOMP_UP = 24.0;
    private static final double DETOUR_FROM = 40.0;
    private static final double CORNER_PASSED = 16.0;
    private static final double GOAL_MOVED = 16.0;
    private static final int REPLAN_EVERY = 100;
    private List<Vec3> route;
    private Vec3 routeGoal;
    private int routeAge;
    private static final double[] STEER_PROBES = new double[]{18.0, 30.0, 44.0};
    private static final double HULL_FRONT = 14.0;
    private double steerReach = STEER_PROBES[STEER_PROBES.length - 1];
    private final Vec3[] checkedHip = new Vec3[3];
    private final Vec3[] checkedFoot = new Vec3[3];
    private static final double[] SWEEP_BENDS = new double[]{0.0, 40.0, -40.0, 80.0, -80.0};
    private static final int SWEEP_SAMPLES = 7;
    private int hornIn;

    public double linkDistance(Entity other) {
        return Math.hypot(other.getX() - this.getX(), other.getZ() - this.getZ());
    }

    public int pilotId() {
        return (Integer)this.entityData.get(DATA_PILOT);
    }

    public ServerPlayer pilot() {
        return this.pilot;
    }

    long order() { return order; }
    public boolean personal() { return control.personal(); }
    public boolean standby() { return control.mode() == TripodControl.Mode.STANDBY; }
    boolean canHarvest() {
        return !dying() && (autonomous() || validPilot(pilot));
    }

    public boolean autonomous() { return control.mode() == TripodControl.Mode.AUTONOMOUS; }
    public UUID ownerUUID() { return control.owner(); }
    public boolean protects(UUID id) { return TripodSafety.protects(this, id); }
    public boolean isOwner(Entity entity) { return entity != null && control.owns(entity.getUUID()); }
    public boolean friendly(Entity entity) { return TripodSafety.allied(this, entity); }

    void prioritize(LivingEntity victim) {
        if (priority != victim) {
            heatRay.cancel();
            brain.cancelProbe();
            endScan();
            route = null;
            steerCheck = 0;
        }
        priority = victim;
        priorityUntil = level().getGameTime() + 1200;
    }

    LivingEntity priority() { return priority; }

    private void checkPriority(ServerLevel sl) {
        if (priority == null) return;
        ServerPlayer owner = ownerUUID() == null ? null : sl.getServer().getPlayerList().getPlayer(ownerUUID());
        if (!autonomous() || !available(owner) || TripodLift.occupied(owner) || sl.getGameTime() >= priorityUntil
            || priority.getPersistentData().hasUUID(PilotSystems.CARRIED)
            || !TripodSafety.legal(this, priority) || sl.getEntity(priority.getUUID()) != priority) {
            priority = null;
            heatRay.cancel();
            brain.forcedLook = null;
            route = null;
        }
    }

    /** Set ownership before insertion. startDeploy initializes the folded legs at the underground position. */
    public void initializeStandby() {
        if (isAddedToLevel() || personal() || invader || !(level() instanceof ServerLevel)) {
            throw new IllegalStateException("Expected a new, non-invasion tripod");
        }
        control = new TripodControl(true, null, "");
    }

    boolean available(ServerPlayer p) {
        return personal() && !invader && isAlive() && !isRemoved() && !dying() && awake() && !deploying()
            && p != null && p.isAlive() && !p.isRemoved() && !p.isSpectator() && p.level() == level()
            && p.serverLevel().getEntity(getUUID()) == this && p.serverLevel().hasChunkAt(blockPosition());
    }

    public boolean lampsOn() { return entityData.get(DATA_LAMPS); }
    public boolean shieldEnabled() { return entityData.get(DATA_SHIELD); }
    public int heldId() { return entityData.get(DATA_HELD); }
    public Component markLabel() { return entityData.get(DATA_MARK); }
    public Vec3 markPosition() { return new Vec3(entityData.get(DATA_MARK_AT)); }
    public int[] units() { return new int[]{entityData.get(DATA_UNIT_A), entityData.get(DATA_UNIT_B), entityData.get(DATA_UNIT_C)}; }

    void setLamps(boolean on) {
        entityData.set(DATA_LAMPS, on);
        if (!on) {
            lampAim = null;
            entityData.set(DATA_SPOT, new Vector3f());
        }
    }

    void setShieldEnabled(boolean on) { entityData.set(DATA_SHIELD, on); }
    void setHeldId(int id) { entityData.set(DATA_HELD, id); }

    void mark(Component label, Vec3 at) {
        entityData.set(DATA_MARK, label);
        entityData.set(DATA_MARK_AT, at.toVector3f());
    }

    void setUnits(int[] ids) {
        entityData.set(DATA_UNIT_A, ids.length > 0 ? ids[0] : 0);
        entityData.set(DATA_UNIT_B, ids.length > 1 ? ids[1] : 0);
        entityData.set(DATA_UNIT_C, ids.length > 2 ? ids[2] : 0);
    }

    public int session() { return entityData.get(DATA_SESSION); }
    public int liftPhase() { return entityData.get(DATA_LIFT); }
    public int liftRider() { return entityData.get(DATA_RIDER); }
    public Vec3 liftPad() { return new Vec3(entityData.get(DATA_PAD)); }
    public float liftAge(float pt) { return (int)level().getGameTime() - entityData.get(DATA_LIFT_AT) + pt; }

    void showLift(int phase, int rider, Vec3 pad) {
        entityData.set(DATA_LIFT_AT, (int)level().getGameTime());
        entityData.set(DATA_RIDER, rider);
        entityData.set(DATA_PAD, pad.toVector3f());
        entityData.set(DATA_LIFT, phase);
    }

    public boolean underHull(ServerPlayer p) {
        return !lift.busy() && belowHull(p);
    }

    boolean canBoard(ServerPlayer p) {
        return belowHull(p) && standby() && isOwner(p) && !p.isPassenger()
            && !legRaised() && !stomping && pilotPodT < 0;
    }

    private boolean belowHull(ServerPlayer p) {
        double dy = hullCenter().y - p.getEyeY();
        return !scanner.busy() && available(p) && pilot == null && TripodControl.below(linkDistance(p), dy);
    }

    private static boolean held(ServerPlayer p, ItemStack stack) {
        return stack.getItem() instanceof TripodController && (stack == p.getMainHandItem() || stack == p.getOffhandItem());
    }

    public String select(ServerPlayer p, ItemStack stack, boolean confirm) {
        if (!underHull(p) || !held(p, stack) || TripodLift.occupied(p)
            || confirm && !getUUID().equals(TripodController.selected(stack))) return "denied";
        var result = control.select(p.getUUID(), level().getGameTime(), confirm);
        if (result == TripodControl.Result.BOUND) resetActions();
        if (result != TripodControl.Result.BUSY && result != TripodControl.Result.DENIED) {
            TripodController.select(stack, getUUID());
        }
        return result.name().toLowerCase(java.util.Locale.ROOT);
    }

    public boolean toggleAI(ServerPlayer p, ItemStack stack) {
        if (scanner.busy() || !available(p) || lift.busy() || pilot != null || TripodLift.occupied(p) || !held(p, stack)
            || !getUUID().equals(TripodController.selected(stack)) || !placed) return false;
        // The hull is about 96 blocks above ground. Measure to the vertical axis from feet to hull.
        double bottom = Math.min(planted[0].y, Math.min(planted[1].y, planted[2].y));
        if (!TripodControl.inRange(linkDistance(p), p.getY(), bottom, hullCenter().y)
            || !control.toggle(p.getUUID())) return false;
        resetActions();
        return true;
    }

    boolean beginPilot(ServerPlayer p) {
        if (!available(p) || liftPhase() != TripodLift.UP || liftRider() != p.getId()
            || p.distanceToSqr(seat(p)) > 0.25 || !lift.holding(p) || p.isPassenger() || !control.board(p.getUUID())) return false;
        resetActions();
        pilot = p;
        lastInput = tickCount;
        heatRay.syncCooldowns();
        entityData.set(DATA_SESSION, random.nextInt());
        entityData.set(DATA_PILOT, p.getId());
        return true;
    }

    public boolean validPilot(ServerPlayer p) {
        return p != null && pilot == p && control.mode() == TripodControl.Mode.PILOTED
            && isOwner(p) && available(p) && lift.holding(p);
    }

    void endPilot(ServerPlayer p) {
        if (p == null || pilot != p || !isOwner(p)) return;
        pilot = null;
        scanner.cancel();
        entityData.set(DATA_PILOT, -1);
        control.leave();
        resetActions();
    }

    private void resetActions() {
        order++;
        systems.reset();
        priority = null;
        direction = turn = 0;
        lastInput = sequence = 0;
        pilotLook = null;
        pilotPodT = -1;
        pilotPodAt = sceneShot = orderedSpot = routeGoal = null;
        route = null;
        routeAge = steerCheck = hornIn = 0;
        speedNow = 0;
        motion = Vec3.ZERO;
        setDeltaMovement(Vec3.ZERO);
        getNavigation().stop();
        setTarget(null);
        setLastHurtByMob(null);
        forced.clear();
        queued.clear();
        stomping = false;
        swing = pressed = -1;
        swingT = 0;
        lowerLeg();
        for (int i = 0; i < 3; i++) {
            if (planted[i] != null) {
                target[i] = planted[i];
                sync(i);
            }
            checkedHip[i] = checkedFoot[i] = null;
        }
        entityData.set(DATA_SWING, (byte)-1);
        entityData.set(DATA_LOOK, new Vector3f());
        entityData.set(DATA_ALARM, false);
        endScan();
        heatRay.cancel();
        brain.cancelProbe();
        int podCooldown = brain.podIn();
        brain = new TripodBrain(this);
        brain.podIn(podCooldown);
        if (level() instanceof ServerLevel sl) {
            if (grabVictimId() >= 0 && sl.getEntity(grabVictimId()) instanceof ServerPlayer v) Aloft.release(v);
            entityData.set(DATA_GRAB, -1);
            harvest.releaseAll(sl);
        }
    }

    Vec3 seat(ServerPlayer p) {
        return searchlightEyeAim()[0].add(forward(getYRot()).scale(1.5)).add(0, -p.getEyeHeight(), 0);
    }

    @Override
    public void startSeenByPlayer(ServerPlayer viewer) {
        super.startSeenByPlayer(viewer);
        scanner.tracking(viewer);
    }

    private void startScanner(PilotInput input) {
        if (!placed || dying() || deploying() || liftPhase() != 0 || heldId() >= 0 || grabVictimId() >= 0
            || scanId() >= 0 || legRaised() || stomping || pilotPodT >= 0 || sceneShot != null) {
            scanner.message("busy");
            return;
        }
        direction = turn = 0;
        speedNow = hornIn = 0;
        motion = Vec3.ZERO;
        setDeltaMovement(Vec3.ZERO);
        getNavigation().stop();
        heatRay.cancel();
        scanner.begin(input);
    }

    void scannerFinished(boolean descend) {
        direction = turn = 0;
        lastInput = tickCount;
        if (descend && validPilot(pilot)) lift.descend(pilot);
    }

    public void acceptInput(ServerPlayer sender, PilotInput input) {
        if (!validPilot(sender) || input.machine() != getId() || input.session() != session()
            || input.scannerSession() != scanner.session()
            || !PilotCommand.validAction(input.action(), input.unit())
            || input.sequence() <= sequence || sender.distanceToSqr(seat(sender)) > 36
            || !PilotCommand.legal(input.direction(), input.turn(), input.yaw(), input.pitch(), input.flags())) return;
        sequence = input.sequence();
        int flags = input.flags();
        if (scanner.busy()) {
            scanner.input(input);
            return;
        }
        if ((input.scannerKeys() & PilotCommand.TOGGLE) != 0 && (flags & PilotCommand.LET_GO) == 0) {
            startScanner(input);
            return;
        }
        if ((flags & PilotCommand.LET_GO) != 0) {
            direction = turn = 0;
            lift.descend(sender);
            return;
        }
        lastInput = tickCount;
        direction = input.direction();
        turn = input.turn();
        pilotLook = Vec3.directionFromRotation(input.pitch(), Mth.wrapDegrees(input.yaw()));
        if (input.action() != 0) {
            systems.accept(sender.serverLevel(), input.action(), input.unit());
            return;
        }
        if ((flags & PilotCommand.HORN) != 0 && level().getGameTime() >= nextHornInput) {
            nextHornInput = level().getGameTime() + 20;
            sound();
        }
        if ((flags & (PilotCommand.FIRE | PilotCommand.RIGHT_FIRE)) != 0) {
            if ((flags & PilotCommand.CAPSULE) != 0) {
                pilotCapsule();
            } else {
                int arm = (flags & PilotCommand.RIGHT_FIRE) != 0 ? PilotCommand.RIGHT_ARM : PilotCommand.LEFT_ARM;
                heatRay.pilotFire(sender, arm);
            }
        }
    }

    public boolean pilotCapsule() {
        if (scanner.busy() || !validPilot(pilot) || stomping || legRaised() || swing >= 0 || liftPhase() != 0) return false;
        Vec3 at = this.pilotTarget();
        if (at != null && this.pilotPodT < 0 && this.awake() && !this.deploying() && !this.dying()) {
            int out = this.crawlersOut();
            this.entityData.set(DATA_SENT, out);
            if (out >= 3) {
                this.level().playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 6.0F, 1.4F);
                return false;
            } else {
                this.pilotPodAt = at;
                this.pilotPodT = 0;
                return true;
            }
        } else {
            return false;
        }
    }

    private void pilotPodTick() {
        if (this.pilotPodT >= 0) {
            if (this.pilotPodT != 0 || this.legRaised() || this.raiseLegToward(this.pilotPodAt)) {
                this.pilotPodT++;
                if (this.pilotPodT == 1) {
                    this.chargeSound();
                }

                if (this.pilotPodT == 40) {
                    ServerPlayer prey = null;
                    double best = 2304.0;

                    for (ServerPlayer p : ((ServerLevel)this.level()).players()) {
                        if (p != this.pilot && TripodSafety.enemy(this, p) && !p.isSpectator() && !p.isCreative() && p.isAlive() && !Vision.seeing(p)) {
                            double d = p.distanceToSqr(this.pilotPodAt);
                            if (d < best) {
                                best = d;
                                prey = p;
                            }
                        }
                    }

                    this.firePod(this.pilotPodAt, prey == null ? null : prey.getUUID());
                    this.entityData.set(DATA_SENT, this.crawlersOut());
                }

                if (this.pilotPodT > 75) {
                    this.lowerLeg();
                    this.pilotPodT = -1;
                }
            }
        }
    }

    private int crawlersOut() {
        if (this.level() instanceof ServerLevel sl) {
            AABB var4 = this.getBoundingBox().inflate(600.0);
            int n = sl.getEntitiesOfClass(CrawlerEntity.class, var4, c -> c.isAlive() && this.getUUID().equals(c.ownerId)).size();
            return n + sl.getEntitiesOfClass(TripodPod.class, var4, p -> !p.hatched() && this.getUUID().equals(p.owner())).size();
        } else {
            return (Integer)this.entityData.get(DATA_SENT);
        }
    }

    public int syncedSent() {
        return (Integer)this.entityData.get(DATA_SENT);
    }

    Vec3 pilotEye() {
        return searchlightEyeAim()[0].add(forward(getYRot()).scale(1.5));
    }

    BlockHitResult pilotHit() {
        Vec3 eye = pilotEye();
        return level().clip(new ClipContext(eye, eye.add(pilotLook.scale(HeatRay.PILOT_RANGE)), Block.COLLIDER, Fluid.NONE, this));
    }

    public Vec3 pilotTarget() {
        return pilotLook == null ? null : pilotHit().getLocation();
    }

    public TripodEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.noCulling = true;
        this.setNoGravity(true);
        this.setPersistenceRequired();
        this.parts = this.makeParts();
        this.setId(ENTITY_COUNTER.getAndAdd(this.parts.length + 1) + 1);
    }

    private TripodPart[] makeParts() {
        List<TripodPart> list = new ArrayList<>();

        for (double[] b : TRIPOD_HULL) {
            list.add(new TripodPart(this, (float)b[3], (float)b[4]));
        }

        for (int leg = 0; leg < 3; leg++) {
            for (int k = 0; k < 20; k++) {
                float w = 3.6F - 1.2F * k / 20.0F;
                list.add(new TripodPart(this, w, w));
            }
        }

        int hullBoxes = TRIPOD_HULL.length;

        for (int k = hullBoxes; k < list.size(); k++) {
            list.get(k).leg = true;
        }

        this.shieldFrom = list.size();

        for (int k = 0; k < Shield.boxes(Shield.FIRST).size(); k++) {
            list.add(new TripodPart(this, 29.0F, 29.0F, true));
        }

        return list.toArray(new TripodPart[0]);
    }

    public void setId(int id) {
        super.setId(id);
        if (this.parts != null) {
            for (int i = 0; i < this.parts.length; i++) {
                this.parts[i].setId(id + 1 + i);
            }
        }
    }

    public boolean isMultipartEntity() {
        return true;
    }

    public PartEntity<?>[] getParts() {
        return this.parts;
    }

    @Override
    public void travel(Vec3 input) {
        if (standby() || scanner.busy()) {
            setDeltaMovement(Vec3.ZERO);
        } else {
            super.travel(input);
        }
    }

    public void tick() {
        super.tick();
        this.updateParts();
        if (this.level() instanceof ServerLevel sl && !this.dying() && !standby() && !scanner.busy()) {
            this.heatRay.tick(sl);
        }

        if (this.level() instanceof ServerLevel sl) {
            Shield.tick(sl, this);
        }

        if (!standby() && this.level() instanceof ServerLevel sl) {
            Panic.tick(sl, this);
        }

        if (this.level() instanceof ServerLevel sl && !this.dying()) {
            this.searchlightTick(sl);
        }
    }

    public Vec3 syncedSpot() {
        return new Vec3((Vector3f)this.entityData.get(DATA_SPOT));
    }

    private void searchlightTick(ServerLevel sl) {
        if (this.awake() && this.isAlive()) {
            if (this.brain.forcedLook != null) {
                this.entityData.set(DATA_LOOK, this.brain.forcedLook.toVector3f());
            }

            if (this.sceneShot != null) {
                this.entityData.set(DATA_LOOK, this.sceneShot.toVector3f());
                if (this.tickCount == this.sceneShotAt) {
                    this.firePod(this.sceneShot, null);
                }

                if (this.tickCount > this.sceneShotAt + 35) {
                    this.lowerLeg();
                    this.sceneShot = null;
                }
            }

            if (!lampsOn()) return;
            Vec3[] ea = this.searchlightEyeAim();
            double time = this.tickCount / 20.0 * this.brain.sweepRate + this.brain.sweepPhase * 10.0;
            Vec3 want = ea[1]
                .add(
                    new Vec3(
                            Math.sin(time * 0.53) + 0.5 * Math.sin(time * 1.31 + 1.0),
                            0.5 * Math.sin(time * 0.71 + 2.0),
                            Math.sin(time * 0.41 + 4.0) + 0.5 * Math.cos(time * 1.13)
                        )
                        .scale(0.04)
                )
                .normalize();
            this.lampAim = this.lampAim == null ? want : this.lampAim.lerp(want, 1.0 - Math.exp(-0.08)).normalize();
            if (this.tickCount % 2 == 0) {
                BlockHitResult hit = sl.clip(new ClipContext(ea[0], ea[0].add(this.lampAim.scale(240.0)), Block.COLLIDER, Fluid.ANY, this));
                this.entityData.set(DATA_SPOT, hit.getLocation().toVector3f());
            }
        } else {
            this.lampAim = null;
        }
    }

    public Vec3[] searchlightEyeAim() {
        Vec3 fwd = forward(this.getYRot());
        Vec3 eye = this.hullCenter().add(0.0, this.bodyLift(), 0.0).add(fwd.scale(LAMP_Z * 1.6F)).add(0.0, LAMP_Y * 1.6F, 0.0);
        if (scanner.crouch() > 0) {
            double a = Math.toRadians(-7 * scanner.crouch());
            double y = (LAMP_Y - HEAD_PIVOT.y) * 1.6, z = (LAMP_Z - HEAD_PIVOT.z) * 1.6;
            eye = eye.add(fwd.scale(z * (Math.cos(a) - 1) - y * Math.sin(a)))
                .add(0, y * (Math.cos(a) - 1) + z * Math.sin(a), 0);
        }
        Vec3 look = this.syncedLook();
        Vec3 aim = look.lengthSqr() < 1.0 ? fwd.add(0.0, -0.5, 0.0).normalize() : look.subtract(eye).normalize();
        Vec3 rest = fwd.scale(0.79).add(0.0, -0.6131, 0.0).normalize();
        if (FILM_HULL) {
            Vec3 left = new Vec3(fwd.z, 0.0, -fwd.x);
            double yaw = Mth.clamp(Math.atan2(aim.dot(left), Math.max(aim.dot(fwd), 0.05)), -Math.toRadians(40.0), Math.toRadians(40.0));
            double restEl = Math.atan2(LAMP_REST.y, LAMP_REST.z);
            double el = Mth.clamp(Math.asin(Mth.clamp(aim.y, -1.0, 1.0)), restEl - Math.toRadians(22.0), restEl + Math.toRadians(14.0));
            Vec3 flat = fwd.scale(Math.cos(yaw)).add(left.scale(Math.sin(yaw)));
            return new Vec3[]{eye, flat.scale(Math.cos(el)).add(0.0, Math.sin(el), 0.0)};
        } else {
            double max = Math.toRadians(40.0);
            double cos = Mth.clamp(aim.dot(rest), -1.0, 1.0);
            if (Math.acos(cos) > max) {
                Vec3 side = aim.subtract(rest.scale(cos));
                side = side.lengthSqr() < 1.0E-8 ? new Vec3(0.0, 1.0, 0.0) : side.normalize();
                aim = rest.scale(Math.cos(max)).add(side.scale(Math.sin(max)));
            }

            return new Vec3[]{eye, aim};
        }
    }

    public void onRemovedFromLevel() {
        scanner.dispose();
        super.onRemovedFromLevel();
        if (this.level() instanceof ServerLevel sl && this.getRemovalReason() != null && this.getRemovalReason().shouldDestroy()) {
            this.harvest.releaseAll(sl);
            if (grabVictimId() >= 0 && sl.getEntity(grabVictimId()) instanceof ServerPlayer v) Aloft.release(v);
        }

        lift.abort();
    }

    public void updateParts() {
        Vec3 hull = this.hullCenter().add(0.0, this.bodyLift(), 0.0);
        Vec3 fwd = forward(this.getYRot());
        Vec3 left = new Vec3(fwd.z, 0.0, -fwd.x);
        Vec3 up = new Vec3(0.0, 1.0, 0.0);
        boolean drawn = this.level().isClientSide && this.rig != null && this.rig.ready();
        if (drawn) {
            hull = this.rig.hull;
            fwd = this.rig.fwd;
            left = this.rig.left;
            up = this.rig.up;
        }

        int n = 0;

        for (double[] b : TRIPOD_HULL) {
            this.parts[n++].centreOn(hull.add(left.scale(b[0])).add(up.scale(b[1])).add(fwd.scale(b[2])));
        }

        for (int i = 0; i < 3; i++) {
            Vec3 foot = this.level().isClientSide
                ? this.syncedFoot(i)
                : (this.planted[i] == null ? null : (this.swing == i ? this.swingFoot() : this.planted[i]));
            if (foot != null && foot.lengthSqr() != 0.0) {
                Vec3[] joints = drawn && this.rig.legs[i].joints[10] != null ? this.rig.legs[i].joints : this.partJoints;
                if (joints == this.partJoints) {
                    double bendNow = this.level().isClientSide ? this.syncedBend(i) : this.bend[i];
                    LegSolver.solve(this.hipWorld(i), foot, LegSolver.outward(this.hullCenter(), foot), bendNow, this.partJoints);
                }

                for (int j = 0; j < 10; j++) {
                    for (int k = 0; k < 2; k++) {
                        this.parts[n++].centreOn(joints[j].lerp(joints[j + 1], (k + 0.5) / 2.0));
                    }
                }
            } else {
                int count = 20;

                for (int k = 0; k < count; k++) {
                    this.parts[n++].centreOn(hull);
                }
            }
        }

        Shield.Frame sf = Shield.frame(hull, fwd, Shield.FIRST);

        for (Vec3 b : Shield.boxes(sf.s())) {
            this.parts[n++].centreOn(sf.c().add(sf.left().scale(b.x)).add(sf.up().scale(b.y)).add(sf.fwd().scale(b.z)));
        }
    }

    public static Builder createAttributes() {
        return Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, 1000.0)
            .add(Attributes.MOVEMENT_SPEED, 0.16)
            .add(Attributes.ATTACK_DAMAGE, 20.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
            .add(Attributes.ARMOR, 10.0)
            .add(Attributes.FOLLOW_RANGE, 256.0);
    }

    void shieldHit(Vec3 local, float strength) {
        this.entityData.set(DATA_SHIELD_HIT, new Vector3f((float)local.x, (float)local.y, (float)local.z).mul(Math.max(0.05F, strength)));
        this.entityData.set(DATA_SHIELD_HITS, (Integer)this.entityData.get(DATA_SHIELD_HITS) + 1);
    }

    public Vector3f shieldHit() {
        return (Vector3f)this.entityData.get(DATA_SHIELD_HIT);
    }

    public int shieldHits() {
        return (Integer)this.entityData.get(DATA_SHIELD_HITS);
    }

    public int huntId(int k) {
        return (Integer)this.entityData.get(DATA_HUNT_ID[k]);
    }

    public int huntStart(int k) {
        return (Integer)this.entityData.get(DATA_HUNT_AT[k]);
    }

    public double huntTime(int k, float partialTick) {
        return this.huntId(k) < 0 ? -1.0 : ((float)(this.level().getGameTime() - this.huntStart(k)) + partialTick) / 20.0;
    }

    void setHunt(int k, int id, int at) {
        this.entityData.set(DATA_HUNT_AT[k], at);
        this.entityData.set(DATA_HUNT_ID[k], id);
    }

    public int scanId() {
        return (Integer)this.entityData.get(DATA_SCAN_ID);
    }

    public double scanTime(float pt) {
        return this.scanId() < 0 ? -1.0 : (float)(this.level().getGameTime() - ((Integer)this.entityData.get(DATA_SCAN_AT)).intValue()) + pt;
    }

    private Vec3 scanFrom() {
        return this.hullCenter().add(0.0, -9.6F, 0.0);
    }

    public boolean exposed(ServerPlayer p) {
        if (!autonomous() || friendly(p)) return false;
        if (!p.isSpectator() && p.isAlive() && !p.isInvisible() && !Vision.seeing(p) && !this.harvest.holds(p)) {
            Vec3 at = p.getEyePosition();
            Vec3 from = this.scanFrom();
            if (at.distanceTo(from) > 160.0) {
                return false;
            } else {
                return !this.level().canSeeSky(BlockPos.containing(at))
                    ? false
                    : this.level().clip(new ClipContext(from, at, Block.COLLIDER, Fluid.NONE, this)).getType() != Type.BLOCK;
            }
        } else {
            return false;
        }
    }

    public void capsuleForScenes(Vec3 at) {
        if (!autonomous()) return;
        this.raiseLegToward(at);
        this.entityData.set(DATA_LOOK, at.toVector3f());
        this.sceneShot = at;
        this.sceneShotAt = this.tickCount + 80;
    }

    public void raysInTests() {
        this.heatRay.inTests = true;
    }

    public void scanSoon() {
        this.nextScanAt = 0;
    }

    public void scan(ServerPlayer p) {
        if (!autonomous() || friendly(p)) return;
        this.entityData.set(DATA_SCAN_ID, p.getId());
        this.entityData.set(DATA_SCAN_AT, (int)this.level().getGameTime());
        this.nextScanAt = this.tickCount + 2400;
        this.scansBegun++;
        this.playSound((SoundEvent)Tripode.CLICK.get(), 3.0F, 0.6F);
    }

    private void endScan() {
        this.entityData.set(DATA_SCAN_ID, -1);
    }

    private void scanTick(ServerLevel sl) {
        int id = this.scanId();
        if (id >= 0) {
            long t = sl.getGameTime() - ((Integer)this.entityData.get(DATA_SCAN_AT)).intValue();
            if (sl.getEntity(id) instanceof ServerPlayer p && !friendly(p) && !this.dying() && this.pilot == null && (t >= 120L || this.exposed(p))) {
                if (t == 120L) {
                    this.scansDone++;
                    this.playSound((SoundEvent)Tripode.TRACKER.get(), 6.0F, 0.7F);
                    this.brain.scanned(p, 400);
                }

                if (t >= 168L) {
                    this.endScan();
                }
            } else {
                this.endScan();
            }
        } else if (this.tickCount % 20 == 0 && this.tickCount >= this.nextScanAt && this.pilot == null && !this.dying() && this.brain.mayScan()) {
            if (!(this.random.nextFloat() >= 0.04F)) {
                ServerPlayer pick = null;

                for (ServerPlayer p : sl.players()) {
                    if (this.exposed(p) && (pick == null || p.distanceToSqr(this) < pick.distanceToSqr(this))) {
                        pick = p;
                    }
                }

                if (pick != null) {
                    this.scan(pick);
                }
            }
        }
    }

    public int mistAt() {
        return (Integer)this.entityData.get(DATA_MIST_AT);
    }

    void setMistAt(int at) {
        this.entityData.set(DATA_MIST_AT, at);
    }

    public boolean shieldDown() {
        return this.level().getGameTime() < ((Integer)this.entityData.get(DATA_SHIELD_DOWN)).intValue();
    }

    public int shieldDownFor() {
        return (int)Math.max(0L, ((Integer)this.entityData.get(DATA_SHIELD_DOWN)).intValue() - this.level().getGameTime());
    }

    void setShieldDownUntil(long until) {
        this.entityData.set(DATA_SHIELD_DOWN, (int)until);
    }

    public boolean dying() {
        return (Integer)this.entityData.get(DATA_DYING_AT) >= 0;
    }

    public double dyingTime(float pt) {
        int at = (Integer)this.entityData.get(DATA_DYING_AT);
        return at < 0 ? 0.0 : ((float)(this.level().getGameTime() - at) + pt) / 20.0;
    }

    public boolean wreck() {
        return this.dying() && this.dyingTime(0.0F) >= 14.0;
    }

    public double fallHeight() {
        return ((Float)this.entityData.get(DATA_FALL)).floatValue();
    }

    public Vec3 plantedFoot(int i) {
        return this.planted[i] != null ? this.planted[i] : this.position();
    }

    boolean griefingNow() {
        return this.griefing();
    }

    public void startDying() {
        if (!this.dying() && this.level() instanceof ServerLevel sl) {
            this.entityData.set(DATA_ALARM, false);
            Vec3 var13 = this.hullCenter().add(0.0, this.bodyLift(), 0.0);
            double ground = Double.NaN;
            double feet = Double.POSITIVE_INFINITY;
            double[] under = new double[25];
            int found = 0;

            for (int fall = -2; fall <= 2; fall++) {
                for (int dz = -2; dz <= 2; dz++) {
                    double g = groundAt(this.level(), var13.x + fall * 7, var13.z + dz * 7, var13.y - 2.0);
                    if (!Double.isNaN(g)) {
                        under[found++] = g;
                    }
                }
            }

            if (found > 0) {
                Arrays.sort(under, 0, found);
                ground = under[found / 3];
            }

            for (int i = 0; i < 3; i++) {
                feet = Math.min(feet, this.plantedFoot(i).y);
            }

            if (Double.isFinite(feet)) {
                ground = Double.isNaN(ground) ? feet : Math.max(ground, feet - 2.0);
            }

            double fall = Double.isNaN(ground) ? 0.0 : Math.max(0.0, var13.y - ground - 9.0);
            this.entityData.set(DATA_FALL, (float)fall);
            this.entityData.set(DATA_DYING_AT, (int)this.level().getGameTime());
            this.setHealth(1.0F);
            this.setDeltaMovement(Vec3.ZERO);
            if (personal() && pilot == null) resetActions();
            lift.abort();

            TripodDeath.begin(sl, this);
            if (this.invader) {
                Invasion.defeated(sl, this);
            }
        }
    }

    public void die(DamageSource source) {
        if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !this.level().isClientSide) {
            this.startDying();
        } else {
            super.die(source);
        }
    }

    InteractionResult searchWreck(Player player) {
        if (!this.wreck()) {
            return InteractionResult.PASS;
        } else if (this.level().isClientSide) {
            return InteractionResult.SUCCESS;
        } else if (this.wreckSearched) {
            player.displayClientMessage(Component.translatable("tripode.epave_tripode.vide"), true);
            return InteractionResult.CONSUME;
        } else {
            this.wreckSearched = true;
            TripodDeath.search((ServerLevel)this.level(), this, player);
            return InteractionResult.CONSUME;
        }
    }

    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        return this.wreck() && hand == InteractionHand.MAIN_HAND ? this.searchWreck(player) : super.mobInteract(player, hand);
    }

    public int cageBroken() {
        return (Integer)this.entityData.get(DATA_CAGE_BROKEN);
    }

    public void setCageBroken(int bars) {
        this.entityData.set(DATA_CAGE_BROKEN, bars);
    }

    public int feedId() {
        return (Integer)this.entityData.get(DATA_FEED_ID);
    }

    public int feedStart() {
        return (Integer)this.entityData.get(DATA_FEED_AT);
    }

    public double feedTime(float partialTick) {
        return this.feedId() < 0 ? -1.0 : ((float)(this.level().getGameTime() - this.feedStart()) + partialTick) / 20.0;
    }

    void setFeed(int id, int at) {
        this.entityData.set(DATA_FEED_AT, at);
        this.entityData.set(DATA_FEED_ID, id);
    }

    public boolean alarmed() {
        return (Boolean)this.entityData.get(DATA_ALARM);
    }

    public FarTripod far() {
        float[] feet = new float[9];
        float[] bends = new float[3];

        for (int i = 0; i < 3; i++) {
            Vector3f f = (Vector3f)this.entityData.get(DATA_FOOT[i]);
            feet[i * 3] = f.x;
            feet[i * 3 + 1] = f.y;
            feet[i * 3 + 2] = f.z;
            bends[i] = (Float)this.entityData.get(DATA_BEND[i]);
        }

        Vector3f l = (Vector3f)this.entityData.get(DATA_LOOK);
        return new FarTripod(
            this.getId(),
            this.getX(),
            this.getY(),
            this.getZ(),
            this.getYRot(),
            feet,
            bends,
            new float[]{l.x, l.y, l.z},
            (Byte)this.entityData.get(DATA_SWING),
            (Integer)this.entityData.get(DATA_STEP_TICKS),
            (Byte)this.entityData.get(DATA_RAISED),
            this.awake(),
            (Integer)this.entityData.get(DATA_AWAKE_AT),
            this.alarmed(),
            this.deploying(), lampsOn(), shieldEnabled()
        );
    }

    public void keepAwake(ServerLevel sl) {
        for (ServerPlayer p : sl.players()) {
            if (Math.hypot(p.getX() - this.getX(), p.getZ() - this.getZ()) <= 640.0) {
                sl.getChunkSource().addRegionTicket(TripodBrain.AWAKE, this.chunkPosition(), 6, this.getId());
                return;
            }
        }
    }

    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (this.level() instanceof ServerLevel sl) {
            this.keepAwake(sl);
        }
    }

    public void applyFar(FarTripod p) {
        for (int i = 0; i < 3; i++) {
            this.entityData.set(DATA_FOOT[i], new Vector3f(p.feet()[i * 3], p.feet()[i * 3 + 1], p.feet()[i * 3 + 2]));
            this.entityData.set(DATA_BEND[i], p.bends()[i]);
        }

        this.entityData.set(DATA_LOOK, new Vector3f(p.look()[0], p.look()[1], p.look()[2]));
        this.entityData.set(DATA_SWING, p.swing());
        this.entityData.set(DATA_STEP_TICKS, p.stepTicks());
        this.entityData.set(DATA_RAISED, p.raised());
        this.entityData.set(DATA_AWAKE, p.awake());
        this.entityData.set(DATA_AWAKE_AT, p.awakeAt());
        this.entityData.set(DATA_ALARM, p.alarm());
        this.entityData.set(DATA_DEPLOYING, p.deploying());
        setLamps(p.lamps());
        setShieldEnabled(p.shield());
    }

    public int grabVictimId() {
        return (Integer)this.entityData.get(DATA_GRAB);
    }

    public double grabTime(float partialTick) {
        return this.grabVictimId() < 0
            ? -1.0
            : ((float)(this.level().getGameTime() - ((Integer)this.entityData.get(DATA_GRAB_AT)).intValue()) + partialTick) / 20.0;
    }

    public boolean deploying() {
        return (Boolean)this.entityData.get(DATA_DEPLOYING);
    }

    public boolean awakeForTests() {
        return this.awake() && !this.deploying;
    }

    public boolean awake() {
        return (Boolean)this.entityData.get(DATA_AWAKE);
    }

    public double awakeFor(float partialTick) {
        return (float)(this.level().getGameTime() - ((Integer)this.entityData.get(DATA_AWAKE_AT)).intValue()) + partialTick;
    }

    public void startDeploy(Vec3 at, double ground) {
        prepareDeployment(at, ground, 0);
        this.clearedY = (int)Math.floor(this.emergeFrom + 6.5);
        this.brokeThrough = false;
        this.setPos(at.x, this.emergeFrom - HULL_OFFSET, at.z);
        this.foldFeet();
    }

    private void prepareDeployment(Vec3 at, double ground, int ticks) {
        deploying = true;
        deployT = ticks;
        deployGround = ground;
        deployBottom = new Vec3(at.x, ground + EMERGE_SIT - 2.0, at.z);
        emergeFrom = ground - EMERGE_DEPTH;
        placed = true;
        entityData.set(DATA_DEPLOYING, true);
        int awakeTicks = ticks - EMERGE - DEPLOY_WAKE;
        entityData.set(DATA_AWAKE, awakeTicks >= 0);
        if (awakeTicks >= 0) entityData.set(DATA_AWAKE_AT, (int)level().getGameTime() - awakeTicks);
    }

    // The emergence entity owns only the storm and quake. Once it has risen, this
    // entity must resume its own motion without digging the same shaft twice.
    private void saveDeployment(CompoundTag tag) {
        CompoundTag state = new CompoundTag();
        state.putInt("Ticks", deployT);
        state.putDouble("Ground", deployGround);
        state.putInt("ClearedY", clearedY);
        state.putBoolean("BrokeThrough", brokeThrough);
        if (swing >= 0) {
            state.putInt("Leg", swing);
            state.putInt("StepTicks", swingT);
            state.putDouble("TargetX", target[swing].x);
            state.putDouble("TargetY", target[swing].y);
            state.putDouble("TargetZ", target[swing].z);
        }
        tag.put("StandbyDeployment", state);
    }

    private void resumeDeployment(CompoundTag state) {
        int ticks = state.getInt("Ticks");
        if (ticks < 0 || ticks >= EMERGE + DEPLOY_DONE) return;
        prepareDeployment(position(), state.getDouble("Ground"), ticks);
        clearedY = state.getInt("ClearedY");
        brokeThrough = state.getBoolean("BrokeThrough");
        int leg = state.contains("Leg") ? state.getInt("Leg") : -1;
        if (leg >= 0 && leg < 3) {
            swing = leg;
            swingT = Mth.clamp(state.getInt("StepTicks"), 0, DEPLOY_STEP - 1);
            swingTicks = DEPLOY_STEP;
            target[leg] = new Vec3(state.getDouble("TargetX"), state.getDouble("TargetY"), state.getDouble("TargetZ"));
            entityData.set(DATA_STEP_TICKS, swingTicks);
            entityData.set(DATA_SWING, (byte)leg);
            sync(leg);
        }
    }

    private void foldFeet() {
        Vec3 c = this.hullCenter();

        for (int i = 0; i < 3; i++) {
            this.planted[i] = this.target[i] = around(new Vec3(c.x, c.y - 97.74300000000001, c.z), this.getYRot(), LEG_ANGLES[i], 12.0);
            this.sync(i);
        }
    }

    private void emergeTick() {
        double u = Mth.clamp(this.deployT / (double)EMERGE, 0.0, 1.0);
        double e = u * u * (3.0 - 2.0 * u);
        double y = Mth.lerp(e, this.emergeFrom, this.deployBottom.y + 2.0) + (u < 1.0 ? 0.25 * Math.sin(this.deployT * 1.1) * (1.0 - u) : 0.0);
        this.setPos(this.deployBottom.x, y - 6.4, this.deployBottom.z);
        this.foldFeet();
        if (this.level() instanceof ServerLevel sl) {
            this.tearOpen(sl, y + 6.5);
        }
    }

    private double holeR() {
        return 21.0;
    }

    private double shaftR() {
        return 13.0;
    }

    private void tearOpen(ServerLevel sl, double top) {
        int to = (int)Math.floor(top) + 1;
        if (to > this.clearedY) {
            BlockPos c = BlockPos.containing(this.deployBottom.x, 0.0, this.deployBottom.z);
            int ground = (int)Math.floor(this.deployGround);
            boolean seen = false;

            for (int y = this.clearedY + 1; y <= to; y++) {
                int span = (int)Math.ceil(this.holeR()) + 2;

                for (int dx = -span; dx <= span; dx++) {
                    for (int dz = -span; dz <= span; dz++) {
                        double r = Math.sqrt(dx * dx + dz * dz);
                        double edge = this.holeR() + 1.5 * Math.sin(Math.atan2(dz, dx) * 5.0 + this.deployBottom.x) + this.random.nextDouble();
                        if (!(r > edge) && (!(r > this.shaftR()) || !(y < ground - (edge - r) * 1.2))) {
                            BlockPos p = new BlockPos(c.getX() + dx, y, c.getZ() + dz);
                            BlockState s = sl.getBlockState(p);
                            if (!s.isAir() && !s.hasBlockEntity() && !(s.getDestroySpeed(sl, p) < 0.0F)) {
                                if (y >= ground - 2 && this.random.nextFloat() < (r > this.shaftR() ? 0.1F : 0.05F) && s.getFluidState().isEmpty()) {
                                    FallingBlockEntity f = FallingBlockEntity.fall(sl, p, s);
                                    double out = 0.25 + this.random.nextDouble() * 0.5;
                                    f.setDeltaMovement(dx / Math.max(1.0, r) * out, 0.45 + this.random.nextDouble() * 0.7, dz / Math.max(1.0, r) * out);
                                    f.dropItem = false;
                                } else {
                                    sl.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                                }

                                if (y >= ground - 3 && this.random.nextFloat() < 0.04F) {
                                    for (ServerPlayer pl : sl.players()) {
                                        sl.sendParticles(
                                            pl,
                                            new BlockParticleOption(ParticleTypes.BLOCK, s),
                                            true,
                                            p.getX() + 0.5,
                                            p.getY() + 0.5,
                                            p.getZ() + 0.5,
                                            6,
                                            0.6,
                                            0.6,
                                            0.6,
                                            0.1
                                        );
                                    }
                                }

                                seen |= y >= ground - 3;
                            }
                        }
                    }
                }
            }

            this.clearedY = to;
            if (seen) {
                sl.playSound(
                    null,
                    this.deployBottom.x,
                    this.deployGround,
                    this.deployBottom.z,
                    SoundEvents.GRAVEL_BREAK,
                    SoundSource.HOSTILE,
                    12.0F,
                    0.4F + this.random.nextFloat() * 0.2F
                );
            }

            if (!this.brokeThrough && to >= ground) {
                this.brokeThrough = true;

                for (ServerPlayer pl : sl.players()) {
                    double d = pl.position().distanceTo(new Vec3(this.deployBottom.x, this.deployGround, this.deployBottom.z));
                    float v = (float)Mth.clamp(1.2 - d / 400.0, 0.3, 1.0);
                    pl.playNotifySound((SoundEvent)SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, v, 0.4F);
                    pl.playNotifySound(SoundEvents.WARDEN_EMERGE, SoundSource.HOSTILE, v, 0.5F);
                    sl.sendParticles(
                        pl, ParticleTypes.EXPLOSION_EMITTER, true, this.deployBottom.x, this.deployGround + 2.0, this.deployBottom.z, 4, 6.0, 1.0, 6.0, 0.0
                    );
                    sl.sendParticles(
                        pl,
                        ParticleTypes.CAMPFIRE_COSY_SMOKE,
                        true,
                        this.deployBottom.x,
                        this.deployGround + 2.0,
                        this.deployBottom.z,
                        120,
                        9.0,
                        2.0,
                        9.0,
                        0.04
                    );
                }
            }

            if (this.brokeThrough && this.deployT % 3 == 0) {
                for (ServerPlayer pl : sl.players()) {
                    sl.sendParticles(
                        pl, ParticleTypes.CAMPFIRE_COSY_SMOKE, true, this.deployBottom.x, this.deployGround + 1.0, this.deployBottom.z, 6, 9.0, 0.5, 9.0, 0.02
                    );
                }
            }
        }
    }

    private void deployTick() {
        this.deployT++;
        if (this.deployT <= EMERGE) {
            this.emergeTick();
        } else {
            int deployT = this.deployT - EMERGE;
            if (this.swing >= 0 && ++this.swingT >= this.swingTicks) {
                this.land(this.swing);
            }

            for (int i = 0; i < 3; i++) {
                if (deployT == 20 + i * DEPLOY_LEG_EVERY) {
                    Vec3 at = around(this.deployBottom, this.getYRot(), LEG_ANGLES[i], DEPLOY_FOOT_OUT);
                    double y = floorAt(this.level(), at.x, at.z, this.deployGround + 24.0);
                    this.target[i] = new Vec3(at.x, Double.isNaN(y) ? this.deployGround : y, at.z);
                    this.swing = i;
                    this.swingT = 0;
                    this.swingTicks = DEPLOY_STEP;
                    this.entityData.set(DATA_STEP_TICKS, this.swingTicks);
                    this.entityData.set(DATA_SWING, (byte)i);
                    this.sync(i);
                    if (this.level() instanceof ServerLevel sl) {
                        sl.playSound(null, this.getX(), this.deployGround, this.getZ(), SoundEvents.PISTON_EXTEND, SoundSource.HOSTILE, 10.0F, 0.3F);
                    }
                }
            }

            double low = this.deployBottom.y + 2.0;
            double high = (this.target[0].y + this.target[1].y + this.target[2].y) / 3.0 + 96.0;
            double u = Mth.clamp((deployT - DEPLOY_RISE_AT) / (double)DEPLOY_RISE, 0.0, 1.0);
            u = u * u * (3.0 - 2.0 * u);
            this.setPos(this.deployBottom.x, Mth.lerp(u, low, high) - 6.4, this.deployBottom.z);
            if (deployT == DEPLOY_WAKE) {
                this.entityData.set(DATA_AWAKE, true);
                this.entityData.set(DATA_AWAKE_AT, (int)this.level().getGameTime());
                this.sound();
            }

            if (deployT >= DEPLOY_DONE) {
                this.deploying = false;
                this.entityData.set(DATA_DEPLOYING, false);
            }
        }
    }

    public void startGrab(ServerPlayer victim) {
        if (!autonomous() || friendly(victim)) return;
        if (this.grabVictimId() < 0) {
            this.entityData.set(DATA_GRAB_AT, (int)this.level().getGameTime());
            this.entityData.set(DATA_GRAB, victim.getId());
            this.sound();
        }
    }

    public static DamageSource taken(ServerLevel sl, Entity direct, Entity cause) {
        return new DamageSource(sl.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(TAKEN), direct, cause);
    }

    private void grabTick() {
        int id = this.grabVictimId();
        if (id >= 0 && this.level() instanceof ServerLevel sl) {
            if (sl.getEntity(id) instanceof ServerPlayer v && !friendly(v) && v.isAlive()) {
                int ticks = (int)(sl.getGameTime() - ((Integer)this.entityData.get(DATA_GRAB_AT)).intValue());
                Aloft.hold(v);
                if (ticks == 80) {
                    sl.playSound(null, v.getX(), v.getY(), v.getZ(), SoundEvents.WARDEN_ATTACK_IMPACT, SoundSource.HOSTILE, 2.0F, 0.5F);
                }

                Vec3 mouth = this.hullCenter().add(0.0, -17.0, 0.0);
                if (ticks == 68) {
                    sl.playSound(null, mouth.x, mouth.y, mouth.z, SoundEvents.IRON_DOOR_OPEN, SoundSource.HOSTILE, 8.0F, 0.35F);
                    sl.playSound(null, mouth.x, mouth.y, mouth.z, SoundEvents.PISTON_EXTEND, SoundSource.HOSTILE, 8.0F, 0.4F);
                    sl.playSound(null, mouth.x, mouth.y, mouth.z, SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 8.0F, 0.5F);
                }

                if (ticks == 92) {
                    sl.playSound(null, mouth.x, mouth.y, mouth.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE, 6.0F, 0.5F);
                }

                if (ticks == 217) {
                    sl.playSound(null, mouth.x, mouth.y, mouth.z, SoundEvents.IRON_DOOR_CLOSE, SoundSource.HOSTILE, 8.0F, 0.35F);
                    sl.playSound(null, mouth.x, mouth.y, mouth.z, SoundEvents.PISTON_CONTRACT, SoundSource.HOSTILE, 8.0F, 0.4F);
                }

                if (ticks >= 220.0) {
                    this.entityData.set(DATA_GRAB, -1);
                    Aloft.release(v);
                    v.hurt(taken(sl, this, this), Float.MAX_VALUE);
                }
            } else {
                this.entityData.set(DATA_GRAB, -1);
                if (sl.getEntity(id) instanceof ServerPlayer gone) {
                    Aloft.release(gone);
                }
            }
        }
    }

    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);

        for (EntityDataAccessor<Vector3f> a : DATA_FOOT) {
            builder.define(a, new Vector3f());
        }

        builder.define(DATA_LOOK, new Vector3f());
        builder.define(DATA_SPOT, new Vector3f());
        builder.define(DATA_ALARM, false);
        builder.define(DATA_SHIELD_HIT, new Vector3f());
        builder.define(DATA_SHIELD_HITS, 0);

        for (EntityDataAccessor<Integer> a : DATA_HUNT_ID) {
            builder.define(a, -1);
        }

        for (EntityDataAccessor<Integer> a : DATA_HUNT_AT) {
            builder.define(a, 0);
        }

        builder.define(DATA_FEED_ID, -1);
        builder.define(DATA_SCAN_ID, -1);
        builder.define(DATA_SCAN_AT, 0);
        builder.define(DATA_FEED_AT, 0);
        builder.define(DATA_MIST_AT, -100000);
        builder.define(DATA_CAGE_BROKEN, 0);
        builder.define(DATA_SHIELD_DOWN, 0);
        builder.define(DATA_DYING_AT, -1);
        builder.define(DATA_FALL, 0.0F);

        for (EntityDataAccessor<Float> a : DATA_BEND) {
            builder.define(a, 0.0F);
        }

        builder.define(DATA_SWING, (byte)-1);
        builder.define(DATA_STEP_TICKS, 46);
        builder.define(DATA_RAISED, (byte)-1);
        builder.define(DATA_SHOTS, 0);
        builder.define(DATA_SENT, 0);
        builder.define(DATA_GRAB, -1);
        builder.define(DATA_DEPLOYING, false);
        builder.define(DATA_AWAKE, true);
        builder.define(DATA_AWAKE_AT, -100000);
        builder.define(DATA_GRAB_AT, 0);
        builder.define(DATA_PILOT, -1);
        builder.define(DATA_SESSION, 0);
        builder.define(DATA_LAMPS, true);
        builder.define(DATA_SHIELD, true);
        builder.define(DATA_HELD, -1);
        builder.define(DATA_MARK, Component.empty());
        builder.define(DATA_MARK_AT, new Vector3f());
        builder.define(DATA_UNIT_A, 0);
        builder.define(DATA_UNIT_B, 0);
        builder.define(DATA_UNIT_C, 0);
        builder.define(DATA_SHARED_READY, 0);
        builder.define(DATA_LEFT_READY, 0);
        builder.define(DATA_RIGHT_READY, 0);
        builder.define(DATA_LIFT, 0);
        builder.define(DATA_RIDER, -1);
        builder.define(DATA_LIFT_AT, 0);
        builder.define(DATA_PAD, new Vector3f());

        for (EntityDataAccessor<Integer> a : DATA_RAY_START) {
            builder.define(a, -100000);
        }

        for (EntityDataAccessor<Vector3f> a : DATA_RAY_AIM) {
            builder.define(a, new Vector3f());
        }
    }

    public int sharedReady() { return entityData.get(DATA_SHARED_READY); }
    void syncShared(long at) { entityData.set(DATA_SHARED_READY, (int)at); }

    public int rayReady(int arm) {
        return entityData.get(arm == PilotCommand.LEFT_ARM ? DATA_LEFT_READY : DATA_RIGHT_READY);
    }

    void syncReady(int arm, long at) {
        entityData.set(arm == PilotCommand.LEFT_ARM ? DATA_LEFT_READY : DATA_RIGHT_READY, (int)at);
    }

    public int rayStart(int arm) {
        return (Integer)this.entityData.get(DATA_RAY_START[arm]);
    }

    public Vec3 rayAim(int arm) {
        return new Vec3((Vector3f)this.entityData.get(DATA_RAY_AIM[arm]));
    }

    void setRay(int arm, int start, Vec3 aim) {
        if ((Integer)this.entityData.get(DATA_RAY_START[arm]) != start) {
            this.entityData.set(DATA_RAY_START[arm], start);
        }

        this.entityData.set(DATA_RAY_AIM[arm], aim.toVector3f());
    }

    public static Vec3 footHome(Vec3 hull, double yawDeg, int leg) {
        return around(hull, yawDeg, LEG_ANGLES[leg], 50.0);
    }

    public void ghostPlace() {
        this.ghost = true;
        this.placeFeet();
    }

    public void ghostWalk(Vec3 to, double pace) {
        this.ghost = true;
        this.tickCount++;
        this.xo = this.getX();
        this.yo = this.getY();
        this.zo = this.getZ();
        this.yRotO = this.getYRot();
        if (!this.placed) {
            this.placeFeet();
        }

        this.moveToward(this.position(), to, 5.0, pace);
        this.gait();
        this.rideOnFeet();
        this.legsAndBlocks();
    }

    public void ghostRay(int arm, int start, Vec3 aim) {
        this.setRay(arm, start, aim);
    }

    public double bodyLift() {
        double lift = -1.0;
        return this.dying() ? lift - TripodDeath.drop(this.dyingTime(0.0F), this.fallHeight()) : lift;
    }

    public Vec3 syncedFoot(int leg) {
        return new Vec3((Vector3f)this.entityData.get(DATA_FOOT[leg]));
    }

    public double syncedBend(int leg) {
        return ((Float)this.entityData.get(DATA_BEND[leg])).floatValue();
    }

    public Vec3 syncedLook() {
        return new Vec3((Vector3f)this.entityData.get(DATA_LOOK));
    }

    public int syncedStepTicks() {
        return (Integer)this.entityData.get(DATA_STEP_TICKS);
    }

    public int syncedShots() {
        return (Integer)this.entityData.get(DATA_SHOTS);
    }

    public int syncedRaised() {
        return (Byte)this.entityData.get(DATA_RAISED);
    }

    public boolean legRaised() {
        return this.raised >= 0;
    }

    boolean raiseLegToward(Vec3 at) {
        if (this.swing >= 0) {
            return false;
        } else {
            Vec3 c = this.hullCenter();
            Vec3 dir = new Vec3(at.x - c.x, 0.0, at.z - c.z).normalize();
            double best = -2.0;

            for (int i = 0; i < 3; i++) {
                double d = LegSolver.outward(c, this.planted[i]).dot(dir);
                if (d > best) {
                    best = d;
                    this.raised = i;
                }
            }

            this.entityData.set(DATA_RAISED, (byte)this.raised);
            return true;
        }
    }

    boolean stomp(Vec3 at) {
        if (!autonomous() && (!validPilot(pilot) || pilotPodT >= 0 || liftPhase() != 0 || stomping
            || !systems.safeStomp(at))) return false;
        if (this.swing < 0 && this.raised < 0 && !this.deploying() && this.level() instanceof ServerLevel sl) {
            int var9 = -1;
            double bestD = Double.MAX_VALUE;

            for (int hip = 0; hip < 3; hip++) {
                double d = this.hipWorld(hip).distanceTo(at);
                if (this.planted[hip] != null && d <= 103.10000000000001 && d < bestD) {
                    bestD = d;
                    var9 = hip;
                }
            }

            if (var9 < 0) {
                return false;
            } else {
                Vec3 hipx = this.hipWorld(var9);
                this.target[var9] = at;
                this.swing = var9;
                this.swingT = 0;
                this.swingTicks = 46;
                this.stomping = true;
                this.swingLift = LegSolver.stepLift(this.level(), this.planted[var9], at, hipx.y);
                this.bend[var9] = 0.0;
                this.entityData.set(DATA_BEND[var9], 0.0F);
                this.entityData.set(DATA_STEP_TICKS, this.swingTicks);
                this.entityData.set(DATA_SWING, (byte)var9);
                this.sync(var9);
                this.sound();
                return true;
            }
        } else {
            return false;
        }
    }

    private static boolean brought(LivingEntity v) {
        return v instanceof CrawlerEntity c ? c.carrying() : CrawlerEntity.holding(v);
    }

    private void stomped(ServerLevel sl, Vec3 at) {
        sl.playSound(null, at.x, at.y, at.z, (SoundEvent)SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 10.0F, 0.55F);
        sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y + 2.0, at.z, 2, 1.5, 1.0, 1.5, 0.0);
        sl.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 3.0, at.z, 60, 3.0, 3.0, 3.0, 0.05);

        for (LivingEntity v : sl.getEntitiesOfClass(
            LivingEntity.class, new AABB(at, at).inflate(8.0, 6.0, 8.0), vx -> vx != this && !friendly(vx) && !(vx instanceof ProbeEntity) && !brought(vx)
        )) {
            double d = Math.hypot(v.getX() - at.x, v.getZ() - at.z);
            if (!(d > 8.0)) {
                v.hurt(this.damageSources().mobAttack(this), d <= 3.0 ? (float)this.getAttributeValue(Attributes.ATTACK_DAMAGE) : 5.0F);
                v.knockback(1.6, v.getX() - at.x, v.getZ() - at.z);
                v.push(0.0, 0.5, 0.0);
            }
        }

        if (this.griefing()) {
            MutableBlockPos p = new MutableBlockPos();
            int r = Mth.ceil(4.5);

            for (int dy = 0; dy <= 24.0; dy++) {
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        double rr = 4.5 + (this.random.nextDouble() - 0.5) * 1.5 + dy * 0.04;
                        if (!(dx * dx + dz * dz > rr * rr)) {
                            p.set(at.x + dx, at.y + dy, at.z + dz);
                            if (LegSolver.hard(this.level(), p) && this.queued.add(p.asLong())) {
                                this.forced.add(p.immutable());
                            }
                        }
                    }
                }
            }
        }
    }

    void lowerLeg() {
        this.raised = -1;
        this.entityData.set(DATA_RAISED, (byte)-1);
    }

    void chargeSound() {
        this.level().playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 24.0F, 0.5F);
    }

    UUID firePod(Vec3 at, UUID target) {
        if (standby() || protects(target) || !autonomous() && !validPilot(pilot)) return null;
        if (this.raised >= 0 && this.level() instanceof ServerLevel sl) {
            Vec3[] var7 = new Vec3[11];
            LegSolver.aim(this.hipWorld(this.raised), at, var7);
            Vec3 from = var7[10];
            TripodPod pod = (TripodPod)((EntityType)Tripode.POD.get()).create(sl);
            if (pod == null) {
                return null;
            } else {
                TripodSafety.inherit(this, pod);
                pod.launch(from, at, this.getUUID(), target);
                sl.addFreshEntity(pod);
                this.entityData.set(DATA_SHOTS, (Integer)this.entityData.get(DATA_SHOTS) + 1);
                sl.playSound(null, from.x, from.y, from.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 16.0F, 0.6F);
                sl.playSound(null, from.x, from.y, from.z, (SoundEvent)Tripode.STOMP.get(), SoundSource.HOSTILE, 14.0F, 1.3F);
                sl.sendParticles(ParticleTypes.LARGE_SMOKE, from.x, from.y, from.z, 40, 1.5, 1.5, 1.5, 0.15);
                sl.sendParticles(ParticleTypes.EXPLOSION, from.x, from.y, from.z, 3, 0.8, 0.8, 0.8, 0.0);
                this.speedNow = 0.0;
                return pod.getUUID();
            }
        } else {
            return null;
        }
    }

    public int syncedSwing() {
        return (Byte)this.entityData.get(DATA_SWING);
    }

    public boolean footsReady() {
        return ((Vector3f)this.entityData.get(DATA_FOOT[0])).lengthSquared() > 0.0F;
    }

    public Vec3 planted(int leg) {
        return this.planted[leg];
    }

    public int steps() {
        return this.steps;
    }

    public int swingingLeg() {
        return this.swing;
    }

    public void standStill(double ground) {
        Vec3 c = this.hullCenter();

        for (int i = 0; i < 3; i++) {
            Vec3 at = around(c, this.getYRot(), LEG_ANGLES[i], 50.0);
            this.entityData.set(DATA_FOOT[i], new Vector3f((float)at.x, (float)ground, (float)at.z));
        }
    }

    public Vec3 hullCenter() {
        return this.position().add(0.0, 6.4, 0.0);
    }

    public Vec3 hipWorld(int leg) {
        return hipAt(this.hullCenter(), this.getYRot(), leg);
    }

    public static Vec3 forward(double yawDeg) {
        double r = Math.toRadians(yawDeg);
        return new Vec3(-Math.sin(r), 0.0, Math.cos(r));
    }

    private static Vec3 around(Vec3 center, double yawDeg, double legDeg, double radius) {
        Vec3 f = forward(yawDeg);
        Vec3 left = new Vec3(f.z, 0.0, -f.x);
        double a = Math.toRadians(legDeg);
        return center.add(f.scale(Math.cos(a) * radius)).add(left.scale(Math.sin(a) * radius));
    }

    private static Vec3 hipAt(Vec3 hull, double yawDeg, int leg) {
        return around(hull, yawDeg, LEG_ANGLES[leg], 8.0).add(0.0, -9.6, 0.0);
    }

    protected void customServerAiStep() {
        super.customServerAiStep();
        if (this.dying()) {
            scanner.destroy();
            if (!this.footsReady() && this.level() instanceof ServerLevel fsl) {
                Vec3 c = this.hullCenter();

                for (int i = 0; i < 3; i++) {
                    Vec3 at = around(c, this.getYRot(), LEG_ANGLES[i], 30.0);
                    double y = floorAt(fsl, at.x, at.z, c.y + 10.0);
                    this.planted[i] = this.target[i] = new Vec3(at.x, Double.isNaN(y) ? this.getY() : y, at.z);
                    this.entityData.set(DATA_FOOT[i], new Vector3f((float)this.planted[i].x, (float)this.planted[i].y, (float)this.planted[i].z));
                }
            }

            if (this.level() instanceof ServerLevel sl) {
                TripodDeath.tick(sl, this);
            }

            this.setDeltaMovement(Vec3.ZERO);
            if (this.level().getGameTime() - ((Integer)this.entityData.get(DATA_DYING_AT)).intValue() > 24000L
                && this.tickCount % 20 == 0
                && this.level() instanceof ServerLevel sl
                && !TripodDeath.seen(sl, this)) {
                this.discard();
            }
        } else {
            if (this.tickCount % 20 == 0 && this.level() instanceof ServerLevel sl) {
                this.keepAwake(sl);
            }

            if (scanner.busy()) {
                if (scanner.state() == ScannerState.BRAKING && swing >= 0) gait();
                scanner.tick();
            }
            this.lift.tick();
            if (level() instanceof ServerLevel server) {
                checkPriority(server);
                if (pilot != null && !scanner.busy()) systems.tick(server);
            }
            if (this.tickCount % 4 == 0 && this.level() instanceof ServerLevel sl) {
                FarTripod far = null;

                for (ServerPlayer p : sl.players()) {
                    if (!(Math.hypot(p.getX() - this.getX(), p.getZ() - this.getZ()) > 640.0) && p.connection.hasChannel(FarTripod.TYPE)) {
                        if (far == null) {
                            far = this.far();
                        }

                        PacketDistributor.sendToPlayer(p, far, new CustomPacketPayload[0]);
                    }
                }
            }

            if (this.deploying) {
                this.deployTick();
            } else {
                if (!this.placed) {
                    this.placeFeet();
                }

                if (scanner.busy()) {
                    if (level() instanceof ServerLevel sl) harvest.tick(sl);
                    return;
                }
                if (standby()) {
                    maintainSupport();
                    return;
                }

                if (this.invader && this.tickCount % 40 == 0) {
                    if (this.leaveAt > 0L) {
                        if (this.cameAt < 0L) {
                            this.cameAt = this.level().getGameTime();
                        }

                        this.brain.leaving = this.level().getDayTime() >= this.leaveAt || this.level().getGameTime() - this.cameAt > 144000L;
                    } else {
                        boolean day = Invasion.isDay(this.level());
                        if (!day) {
                            this.sawNight = true;
                        }

                        this.brain.leaving = day && this.sawNight;
                    }
                }

                this.walk();
                this.gait();
                this.rideOnFeet();
                this.legsAndBlocks();
                this.breakForced();
                this.horn();
                if (autonomous()) this.grabTick();
                if (this.awake() && !this.deploying && this.level() instanceof ServerLevel sl) {
                    this.harvest.tick(sl);
                    if (autonomous() && priority == null) this.scanTick(sl);
                }
            }
        }
    }

    private void maintainSupport() {
        if (tickCount % 20 != 0) return;
        for (int i = 0; i < 3; i++) {
            Vec3 foot = planted[i];
            if (!level().hasChunkAt(BlockPos.containing(foot))) continue;
            double y = floorAt(level(), foot.x, foot.z, foot.y + 4);
            if (Double.isFinite(y) && y != foot.y) {
                planted[i] = target[i] = new Vec3(foot.x, y, foot.z);
                sync(i);
            }
        }
    }

    private void placeFeet() {
        Vec3 hull = this.position();
        double ground = floorAt(this.level(), hull.x, hull.z, hull.y + 8.0);
        if (Double.isNaN(ground)) {
            ground = hull.y;
        }

        this.setPos(hull.x, ground + 96.0 - 6.4, hull.z);

        for (int i = 0; i < 3; i++) {
            Vec3 at = around(this.position(), this.getYRot(), LEG_ANGLES[i], 50.0);
            double y = floorAt(this.level(), at.x, at.z, ground + 32.0);
            this.planted[i] = this.target[i] = new Vec3(at.x, Double.isNaN(y) ? ground : y, at.z);
            this.sync(i);
        }

        this.placed = true;
    }

    private void sync(int leg) {
        this.entityData.set(DATA_FOOT[leg], new Vector3f((float)this.target[leg].x, (float)this.target[leg].y, (float)this.target[leg].z));
    }

    private void walk() {
        Vec3 here = this.position();
        Vec3 to = this.orderedSpot;
        double stop = 5.0;
        double pace = this.orderedPace;
        if (priority != null) {
            brain.forcedLook = priority.getBoundingBox().getCenter();
            entityData.set(DATA_ALARM, true);
            double distance = linkDistance(priority);
            // Approach out-of-range targets. Inside range, face the target without walking across the threshold.
            boolean visible = distance <= 230 && harvest.visible(priority);
            if (TripodControl.close(distance) && visible) {
                stopDriving();
                setDeltaMovement(Vec3.ZERO);
            } else {
                moveToward(here, priority.position(), visible ? 210 : 10, 1);
            }
            return;
        }
        if (autonomous()) this.brain.stompTick();
        if (this.pilot != null) {
            drive(here);
            return;
        } else if (autonomous() && !this.quiet) {
            this.brain.tick();
            if (to == null) {
                to = this.brain.goal();
                stop = this.brain.stopDistance();
                pace = this.brain.pace();
            }

            if (this.grabVictimId() >= 0) {
                to = null;
            }

            if (this.tickCount % 10 == 0) {
                TripodBrain.State st = this.brain.state();
                this.entityData.set(DATA_ALARM, st != TripodBrain.State.PATROL && st != TripodBrain.State.LEAVE);
            }

            Vec3 eyes = this.brain.lookAt();
            if (eyes != null) {
                this.entityData.set(DATA_LOOK, new Vector3f((float)eyes.x, (float)eyes.y, (float)eyes.z));
            }
        }

        this.moveToward(here, to, stop, pace);
    }

    private void drive(Vec3 here) {
        if (tickCount - lastInput > PilotCommand.TIMEOUT) {
            direction = turn = 0;
            pilotLook = null;
            brain.forcedLook = null;
            if (syncedLook().lengthSqr() > 0) entityData.set(DATA_LOOK, new Vector3f());
            if (pilotPodT >= 0 && pilotPodT < PILOT_POD_AIM) {
                lowerLeg();
                pilotPodT = -1;
                pilotPodAt = null;
            }
            heatRay.stopManual();
            if (tickCount - lastInput == PilotCommand.TIMEOUT + 1) systems.reset();
        }
        if (stomping) {
            stopDriving();
        } else if (pilotPodT >= 0) {
            pilotPodTick();
            stopDriving();
        } else {
            float yaw = getYRot() + turn * (float)Math.toDegrees(TURN_RATE);
            if (turn != 0 && supported(here, yaw) && clearCabin(here, yaw)) {
                setYRot(yaw);
                yBodyRot = yHeadRot = yaw;
            }
            double heading = getYRot() + PilotCommand.offset(direction);
            double speed = getAttributeValue(Attributes.MOVEMENT_SPEED);
            Vec3 step = forward(heading).scale(speed);
            Vec3 next = here.add(step);
            if (direction == PilotCommand.STOP || hullBlocked(heading)
                || !supported(next, getYRot()) || !clearCabin(next, getYRot())) {
                stopDriving();
            } else {
                speedNow = speed;
                motion = step;
                setPos(next.x, next.y, next.z);
            }
        }
        setDeltaMovement(Vec3.ZERO);
        if (pilotLook != null) {
            brain.forcedLook = pilotTarget();
            entityData.set(DATA_LOOK, brain.forcedLook.toVector3f());
        }
        if (tickCount % 20 == 0) entityData.set(DATA_SENT, crawlersOut());
        if (tickCount % 10 == 0) entityData.set(DATA_ALARM, true);
    }

    private void stopDriving() {
        speedNow = 0;
        motion = Vec3.ZERO;
    }

    private boolean supported(Vec3 next, float yaw) {
        Vec3 hull = next.add(0, 6.4, 0);
        for (int i = 0; i < 3; i++) {
            Vec3 foot = i == swing ? target[i] : planted[i];
            if (foot == null || hipAt(hull, yaw, i).distanceToSqr(foot) > 104.6 * 104.6
                || flatDist(foot, footHome(hull, yaw, i)) > 42) return false;
        }
        return true;
    }

    private boolean clearCabin(Vec3 next, float yaw) {
        Vec3 at = next.add(0, 6.4 + bodyLift() + LAMP_Y * 1.6F, 0).add(forward(yaw).scale(LAMP_Z * 1.6F + 1.5));
        AABB space = new AABB(at, at).inflate(0.45, 0.65, 0.45).expandTowards(0, -1.45, 0);
        return level().getWorldBorder().isWithinBounds(space) && level().noCollision(pilot, space);
    }

    private void moveToward(Vec3 here, Vec3 to, double stop, double pace) {
        double wanted = 0.0;
        if (to != null) {
            Vec3 flat = new Vec3(to.x - here.x, 0.0, to.z - here.z);
            double dist = flat.length();
            double base = this.getAttributeValue(Attributes.MOVEMENT_SPEED);
            if (dist > stop) {
                wanted = base * pace * Mth.clamp((dist - stop) / 20.0, 0.25, 1.0);
            }

            Vec3 aim = this.detour(here, to);
            Vec3 heading = new Vec3(aim.x - here.x, 0.0, aim.z - here.z);
            if (dist > 0.001 && heading.lengthSqr() > 1.0E-6) {
                double want = Math.toDegrees(Math.atan2(-heading.x, heading.z));
                if (--this.steerCheck <= 0) {
                    this.steerCheck = 6;
                    this.steerReach = Math.max(STEER_PROBES[0], heading.length() + 14.0);
                    this.steerAngle = this.steer(want);
                }

                want += this.steerAngle;
                double turn = Math.toDegrees(TURN_RATE);
                float yaw = (float)(this.getYRot() + Mth.clamp(Mth.wrapDegrees(want - this.getYRot()), -turn, turn));
                this.setYRot(yaw);
                this.yBodyRot = yaw;
                this.yHeadRot = yaw;
                if (Math.abs(Mth.wrapDegrees(want - yaw)) > 50.0) {
                    wanted *= 0.15;
                }
            }
        }

        for (int i = 0; i < 3; i++) {
            if (i != this.swing && this.planted[i] != null) {
                if (flatDist(this.planted[i], this.home(i)) > 42.0) {
                    wanted *= 0.4;
                }

                if (this.hipWorld(i).distanceTo(this.planted[i]) > 104.60000000000001) {
                    wanted *= 0.1;
                }
            }
        }

        this.speedNow = this.speedNow + (wanted - this.speedNow) * 0.02;
        Vec3 dir = forward(this.getYRot());
        this.motion = dir.scale(this.speedNow);
        this.setPos(here.x + this.motion.x, this.getY(), here.z + this.motion.z);
        this.setDeltaMovement(Vec3.ZERO);
    }

    private double steer(double heading) {
        double[] tries = new double[]{0.0, 30.0, -30.0, 60.0, -60.0, 90.0, -90.0, 120.0, -120.0};
        double keep = this.steerAngle;
        if (keep != 0.0 && !this.hullBlocked(heading + keep) && this.hullBlocked(heading)) {
            return keep;
        } else {
            for (double t : tries) {
                if (!this.hullBlocked(heading + t)) {
                    return t;
                }
            }

            return keep;
        }
    }

    public double speedForTests() {
        return this.speedNow;
    }

    private Vec3 detour(Vec3 here, Vec3 goal) {
        if (Math.hypot(goal.x - here.x, goal.z - here.z) < 40.0) {
            this.route = null;
            return goal;
        } else {
            if (this.route == null || ++this.routeAge > 100 || Math.hypot(goal.x - this.routeGoal.x, goal.z - this.routeGoal.z) > 16.0) {
                this.route = new ArrayList<>(Detour.plan(this.level(), here, goal, this.hullCenter().y, forward(this.getYRot())));
                this.routeGoal = goal;
                this.routeAge = 0;
            }

            while (this.route.size() > 1 && Math.hypot(this.route.get(0).x - here.x, this.route.get(0).z - here.z) < 16.0) {
                this.route.remove(0);
            }

            return this.route.get(0);
        }
    }

    public static String detourStats() {
        return Detour.stats();
    }

    public List<Vec3> route() {
        return this.route == null ? List.of() : List.copyOf(this.route);
    }

    private boolean hullBlocked(double heading) {
        Vec3 c = this.hullCenter();
        Vec3 f = forward(heading);
        Vec3 left = new Vec3(f.z, 0.0, -f.x);
        MutableBlockPos p = new MutableBlockPos();

        for (double d : STEER_PROBES) {
            if (d > this.steerReach) {
                break;
            }

            for (double side : new double[]{-20.0, 0.0, 20.0}) {
                Vec3 at = c.add(f.scale(d)).add(left.scale(side));

                for (double dy : new double[]{-40.0, -5.0, 0.0, 8.0}) {
                    p.set(at.x, at.y + dy, at.z);
                    if (LegSolver.hard(this.level(), p)) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private Vec3 home(int leg) {
        double hurry = this.hurry();
        Vec3 lead = this.motion.scale(50.0 + hurry * 20.0);
        double max = 16.0 + hurry * 8.0;
        if (lead.length() > max) {
            lead = lead.normalize().scale(max);
        }

        return around(this.position(), this.getYRot(), LEG_ANGLES[leg], 50.0).add(lead);
    }

    private double hurry() {
        return Mth.clamp((this.speedNow - 0.16) / 0.1706, 0.0, 1.0);
    }

    private int stepTicks() {
        return (int)Math.round(Mth.lerp(this.hurry(), 46.0, 26.0));
    }

    private static double flatDist(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    private void gait() {
        if (this.swing >= 0) {
            this.swingT++;
            if (this.swingT >= this.swingTicks) {
                this.land(this.swing);
            }
        } else {
            boolean moving = this.speedNow > 0.02;
            double threshold = moving ? 16.0 : 5.0;
            int best = -1;
            double bestNeed = 0.0;
            boolean checkClear = this.tickCount % 10 == 0;

            for (int i = 0; i < 3; i++) {
                if (i != this.raised && (i != this.pressed || this.tickCount >= this.pressedTill)) {
                    double d = flatDist(this.planted[i], this.home(i));
                    double need = d > threshold ? d : 0.0;
                    if (checkClear
                        && Double.isNaN(
                            LegSolver.clearAngle(this.level(), this.hipWorld(i), this.planted[i], LegSolver.outward(this.hullCenter(), this.planted[i]), 0.0)
                        )
                        && this.clearFoothold(i) != null) {
                        need += 100.0;
                    }

                    if (this.level().getBlockState(BlockPos.containing(this.planted[i].x, this.planted[i].y - 0.5, this.planted[i].z)).isAir()) {
                        need += 200.0;
                    }

                    if (need > bestNeed) {
                        bestNeed = need;
                        best = i;
                    }
                }
            }

            if (best >= 0) {
                Vec3 spot = this.foothold(best);
                if (spot != null) {
                    this.target[best] = spot;
                    this.swing = best;
                    this.swingT = 0;
                    this.swingTicks = this.stepTicks();
                    this.entityData.set(DATA_STEP_TICKS, this.swingTicks);
                    Vec3 bestHip = this.hipWorld(best);
                    this.swingLift = LegSolver.stepLift(this.level(), this.planted[best], spot, bestHip.y);
                    double sweep = this.sweepBend(bestHip, this.planted[best], spot);
                    if (Double.isNaN(sweep)) {
                        sweep = 0.0;
                        this.clearSweep(bestHip, this.planted[best], spot);
                    }

                    this.bend[best] = sweep;
                    this.entityData.set(DATA_BEND[best], (float)sweep);
                    this.entityData.set(DATA_SWING, (byte)best);
                    this.sync(best);
                }
            }
        }
    }

    private Vec3 foothold(int leg) {
        Vec3 want = this.home(leg);
        Vec3 hip = this.hipWorld(leg);
        Vec3 from = this.planted[leg];
        Vec3 spot = this.clearFoothold(leg);
        return spot != null ? spot : this.foothold(want, hip, from, false, true);
    }

    private Vec3 clearFoothold(int leg) {
        Vec3 want = this.home(leg);
        Vec3 hip = this.hipWorld(leg);
        Vec3 from = this.planted[leg];

        for (boolean strict : new boolean[]{true, false}) {
            Vec3 spot = this.foothold(want, hip, from, strict, false);
            if (spot != null) {
                return spot;
            }
        }

        return null;
    }

    private boolean covered(double x, double y, double z, double top) {
        MutableBlockPos p = new MutableBlockPos();

        for (double yy = y + 2.5; yy < top; yy++) {
            p.set(x, yy, z);
            if (LegSolver.hard(this.level(), p)) {
                return true;
            }
        }

        return false;
    }

    private Vec3 foothold(Vec3 want, Vec3 hip, Vec3 from, boolean strict, boolean forcing) {
        for (int ring = 0; ring <= 3; ring++) {
            int count = ring == 0 ? 1 : 8;

            for (int k = 0; k < count; k++) {
                double a = (Math.PI * 2) * k / count;
                double x = want.x + Math.cos(a) * ring * 8.0;
                double z = want.z + Math.sin(a) * ring * 8.0;
                double y = floorAt(this.level(), x, z, hip.y - 2.0);
                if (!Double.isNaN(y) && !(y > hip.y - 30.0) && !this.covered(x, y, z, hip.y)) {
                    Vec3 foot = new Vec3(x, y, z);
                    if (strict) {
                        double over = LegSolver.highestUnder(this.level(), from, foot, hip.y - 12.0);
                        if (!Double.isNaN(over) && over > hip.y - 12.0 - 8.0 || Double.isNaN(this.sweepBend(hip, from, foot))) {
                            continue;
                        }
                    }

                    if (forcing
                        ? hip.distanceTo(foot) <= 105.10000000000001
                        : !Double.isNaN(LegSolver.clearAngle(this.level(), hip, foot, LegSolver.outward(this.hullCenter(), foot), 0.0))) {
                        return foot;
                    }
                }
            }
        }

        return null;
    }

    public static double groundAt(Level level, double x, double z, double top) {
        return groundAt(level, x, z, top, false);
    }

    public static double floorAt(Level level, double x, double z, double top) {
        return groundAt(level, x, z, top, true);
    }

    private static double groundAt(Level level, double x, double z, double top, boolean throughFluids) {
        MutableBlockPos p = new MutableBlockPos(x, top, z);
        if (LegSolver.hard(level, p)) {
            return Double.NaN;
        } else {
            int min = level.getMinBuildHeight();

            for (int y = Mth.floor(top); y >= min; y--) {
                p.setY(y);
                if (LegSolver.hard(level, p) || !throughFluids && !level.getFluidState(p).isEmpty()) {
                    VoxelShape shape = level.getBlockState(p).getCollisionShape(level, p);
                    return y + (shape.isEmpty() ? 1.0 : shape.max(Axis.Y));
                }
            }

            return Double.NaN;
        }
    }

    private void legsAndBlocks() {
        if (this.tickCount % 2 == 0) {
            if (this.swing >= 0 && !(stomping && pilot != null)) {
                Vec3 foot = this.swingFoot();
                Vec3 hip = this.hipWorld(this.swing);
                Vec3 out = LegSolver.outward(this.hullCenter(), foot);
                if (this.griefing() && this.forced.size() < 1500 && !LegSolver.clearAt(this.level(), hip, foot, out, this.bend[this.swing])) {
                    this.queueLegBlocks(hip, foot, out, this.bend[this.swing]);
                }
            }

            int i = this.tickCount % 3;
            if (i != this.swing && i != this.raised) {
                Vec3 foot = this.planted[i];
                Vec3 hip = this.hipWorld(i);
                Vec3 out = LegSolver.outward(this.hullCenter(), foot);
                if (this.checkedHip[i] == null
                    || !(this.checkedHip[i].distanceToSqr(hip) < 0.04)
                    || !foot.equals(this.checkedFoot[i])
                    || this.tickCount % 40 < 3) {
                    this.checkedHip[i] = hip;
                    this.checkedFoot[i] = foot;
                    double clear = LegSolver.clearAngle(this.level(), hip, foot, out, this.bend[i]);
                    if (Double.isNaN(clear)) {
                        this.bend[i] = 0.0;
                        if (this.griefing() && this.forced.size() < 1500) {
                            this.queueLegBlocks(hip, foot, out, 0.0);
                        }
                    } else {
                        this.bend[i] = clear;
                    }

                    this.entityData.set(DATA_BEND[i], (float)this.bend[i]);
                }
            }
        }
    }

    private double sweepBend(Vec3 hip, Vec3 from, Vec3 to) {
        double lift = LegSolver.stepLift(this.level(), from, to, hip.y);
        Vec3 drift = this.motion.scale(this.stepTicks());
        Vec3 hull = this.hullCenter();

        for (double a : SWEEP_BENDS) {
            boolean clear = true;

            for (int k = 1; k <= 7 && clear; k++) {
                double u = k / 8.0;
                Vec3 foot = footAt(from, to, lift, u);
                clear = LegSolver.clearAt(this.level(), hip.add(drift.scale(u)), foot, LegSolver.outward(hull.add(drift.scale(u)), foot), a);
            }

            if (clear) {
                return a;
            }
        }

        return Double.NaN;
    }

    private void clearSweep(Vec3 hip, Vec3 from, Vec3 to) {
        if (this.griefing()) {
            double lift = LegSolver.stepLift(this.level(), from, to, hip.y);
            Vec3 drift = this.motion.scale(this.stepTicks());
            Vec3 hull = this.hullCenter();

            for (int k = 1; k <= 7; k++) {
                double u = k / 8.0;
                Vec3 foot = footAt(from, to, lift, u);
                this.queueLegBlocks(hip.add(drift.scale(u)), foot, LegSolver.outward(hull.add(drift.scale(u)), foot), 0.0);
            }
        }
    }

    private void queueLegBlocks(Vec3 hip, Vec3 foot, Vec3 out, double angle) {
        Vec3[] joints = new Vec3[11];
        LegSolver.solve(hip, foot, out, angle, joints);
        double r = 1.9;

        for (int i = 0; i < 10; i++) {
            for (double s = 0.0; s < 1.0; s += 0.08) {
                Vec3 c = joints[i].lerp(joints[i + 1], s);
                if (!(c.distanceTo(foot) < 3.0)) {
                    for (double dx = -r; dx <= r; dx += r / 2.0) {
                        for (double dy = -r; dy <= r; dy += r / 2.0) {
                            for (double dz = -r; dz <= r; dz += r / 2.0) {
                                if (!(dx * dx + dy * dy + dz * dz > r * r * 1.1)) {
                                    BlockPos p = BlockPos.containing(c.x + dx, c.y + dy, c.z + dz);
                                    if (p.getY() >= foot.y && LegSolver.hard(this.level(), p) && this.queued.add(p.asLong())) {
                                        this.forced.add(p);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    public Vec3 swingFoot() {
        return footAt(this.planted[this.swing], this.target[this.swing], this.swingLift, Mth.clamp((double)this.swingT / this.swingTicks, 0.0, 1.0));
    }

    private static Vec3 footAt(Vec3 from, Vec3 to, double lift, double u) {
        double e = u * u * (3.0 - 2.0 * u);
        double s = Math.sin(Math.PI * u);
        return from.lerp(to, e).add(0.0, lift * Math.pow(s, 0.8) * (u < 0.5 ? 1.0 : 1.0 - 0.15 * (u - 0.5)), 0.0);
    }

    private void breakForced() {
        if (!this.forced.isEmpty() && this.level() instanceof ServerLevel sl) {
            if (!this.griefing()) {
                this.forced.clear();
                this.queued.clear();
            } else {
                boolean traces = Traces.on(sl);
                Vec3 way = forward(this.getYRot());

                for (int n = 0; n < 120 && !this.forced.isEmpty(); n++) {
                    BlockPos p = this.forced.poll();
                    this.queued.remove(p.asLong());
                    if (TripodSafety.supports(this, p)) continue;
                    BlockState s = sl.getBlockState(p);
                    if (!s.isAir() && !(s.getDestroySpeed(sl, p) < 0.0F) && s.getFluidState().isEmpty() && (!traces || !Traces.fell(sl, p, s, way, this))) {
                        if (traces ? Traces.rubble(sl, p, s, this.random) : this.random.nextInt(16) == 0) {
                            FallingBlockEntity falling = FallingBlockEntity.fall(sl, p, s);
                            TripodSafety.inherit(this, falling);
                            falling.dropItem = false;
                            if (traces) {
                                Vec3 out = new Vec3(p.getX() + 0.5 - this.getX(), 0.0, p.getZ() + 0.5 - this.getZ());
                                if (out.lengthSqr() > 1.0E-4) {
                                    Vec3 side = new Vec3(out.z, 0.0, -out.x).normalize().scale(this.random.nextBoolean() ? 1.0 : -1.0);
                                    falling.setDeltaMovement(side.scale(0.6 + this.random.nextDouble() * 0.3).add(0.0, 0.2, 0.0));
                                }
                            }

                            sl.levelEvent(2001, p, net.minecraft.world.level.block.Block.getId(s));
                        } else {
                            if (n % 3 == 0) {
                                sl.levelEvent(2001, p, net.minecraft.world.level.block.Block.getId(s));
                            }

                            sl.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                        }
                    }
                }
            }
        }
    }

    private boolean griefing() {
        return !this.ghost && this.level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
    }

    private void land(int leg) {
        if (stomping && pilot != null && (!validPilot(pilot) || !systems.safeStomp(target[leg])
            || hipWorld(leg).distanceTo(target[leg]) > 103.1)) {
            target[leg] = planted[leg];
            sync(leg);
            stomping = false;
            swing = -1;
            entityData.set(DATA_SWING, (byte)-1);
            return;
        }
        this.planted[leg] = this.target[leg];
        this.swing = -1;
        this.steps++;
        this.entityData.set(DATA_SWING, (byte)-1);
        Vec3 at = this.planted[leg];
        boolean wasStomp = this.stomping;
        this.stomping = false;
        if (wasStomp) {
            this.pressed = leg;
            this.pressedTill = this.tickCount + 24;
        }

        if (this.level() instanceof ServerLevel sl) {
            if (wasStomp) {
                this.stomped(sl, at);
            }

            sl.playSound(null, at.x, at.y, at.z, (SoundEvent)Tripode.STOMP.get(), SoundSource.HOSTILE, 19.0F, 0.92F + this.random.nextFloat() * 0.14F);
            BlockState under = sl.getBlockState(BlockPos.containing(at.x, at.y - 0.5, at.z));
            if (!under.isAir()) {
                sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, under), at.x, at.y + 0.2, at.z, 120, 4.5, 0.3, 4.5, 0.2);
            }

            sl.sendParticles(ParticleTypes.POOF, at.x, at.y + 0.5, at.z, 50, 5.0, 0.5, 5.0, 0.1);
            // Planting the legs of an unbound standby tripod is not an attack.
            if (!wasStomp && !standby()) {
                for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(6.5, 4.0, 6.5), ex -> ex != this && !friendly(ex) && !brought(ex))) {
                    e.hurt(this.damageSources().mobAttack(this), (float)this.getAttributeValue(Attributes.ATTACK_DAMAGE));
                    e.knockback(1.2, e.getX() - at.x, e.getZ() - at.z);
                }
            }

            if (sl.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
                this.crush(sl, at);
            }

            if (!wasStomp && !personal()) {
                WeedHooks.footfall.at(sl, this.planted[leg], this.random);
            }
        }
    }

    private void crush(ServerLevel sl, Vec3 at) {
        BlockPos c = BlockPos.containing(at);

        for (BlockPos p : BlockPos.betweenClosed(c.offset(-5, 0, -5), c.offset(5, 8, 5))) {
            BlockState s = sl.getBlockState(p);
            if (!s.isAir()
                && (
                    s.is(BlockTags.LEAVES)
                        || s.is(net.neoforged.neoforge.common.Tags.Blocks.GLASS_BLOCKS)
                        || s.is(net.neoforged.neoforge.common.Tags.Blocks.GLASS_PANES)
                        || s.canBeReplaced()
                )) {
                if (!TripodSafety.supports(this, p)) sl.destroyBlock(p, false, this);
            }
        }
    }

    private void rideOnFeet() {
        double sum = 0.0;
        double low = Double.MAX_VALUE;
        Vec3 c = this.hullCenter();

        for (int i = 0; i < 3; i++) {
            Vec3 h = this.home(i);
            double next = floorAt(this.level(), h.x, h.z, c.y - 2.0);
            double y = Double.isNaN(next) ? this.target[i].y : Math.min(this.target[i].y, next);
            sum += y;
            low = Math.min(low, y);
        }

        double want = (sum / 3.0 + low) / 2.0 + 96.0;
        double[][] around = new double[][]{{0.0, 0.0}, {22.0, 0.0}, {-22.0, 0.0}, {0.0, 22.0}, {0.0, -22.0}};

        for (double[] o : around) {
            double g = floorAt(this.level(), c.x + o[0], c.z + o[1], c.y - 4.0);
            if (!Double.isNaN(g)) {
                want = Math.max(want, g + 22.0);
            }
        }

        want = Math.min(want, low + 104.0);

        for (int i = 0; i < 3; i++) {
            Vec3 hip = this.hipWorld(i);
            double flat = flatDist(hip, this.target[i]);
            double reach = 104.10000000000001;
            if (flat < reach) {
                want = Math.min(want, this.target[i].y + Math.sqrt(reach * reach - flat * flat) + 9.6);
            }
        }

        double dy = Mth.clamp(want - c.y, -0.1, 0.1);
        this.setPos(this.getX(), this.getY() + dy, this.getZ());
    }

    public void startle() {
        if (this.hornIn <= 0) {
            if (this.alarmed()) {
                this.sound();
            } else {
                this.entityData.set(DATA_ALARM, true);
                this.hornIn = 31;
            }
        }
    }

    private void horn() {
        if (this.hornIn > 0 && --this.hornIn == 0) {
            this.sound();
            this.nextHorn = 1400 + this.random.nextInt(1400);
        } else if (!this.quiet && --this.nextHorn <= 0 && this.hornIn <= 0) {
            if (this.level().getNearestPlayer(this, 800.0) != null) {
                this.sound();
            }

            this.nextHorn = 1400 + this.random.nextInt(1400);
        }
    }

    public void sound() {
        if (this.level() instanceof ServerLevel sl) {
            Vec3 var10 = this.position();

            for (ServerPlayer p : sl.players()) {
                double d = p.position().distanceTo(var10);
                if (!(d > 800.0)) {
                    Vec3 to = d < 1.0 ? Vec3.ZERO : var10.subtract(p.position()).scale(1.0 / d);
                    Vec3 at = p.getEyePosition().add(to.scale(Math.min(d, 40.0)));
                    float volume = (float)Math.max(0.45, 1.0 - d / 800.0);
                    p.connection.send(new ClientboundSoundPacket(Tripode.HORN, SoundSource.HOSTILE, at.x, at.y, at.z, volume, 1.0F, this.random.nextLong()));
                }
            }
        }
    }

    public boolean isPushable() {
        return false;
    }

    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    public boolean isInvulnerableTo(DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.isInvulnerableTo(source);
        } else if (this.dying()) {
            return true;
        } else if (Shield.owns(this) && !this.shieldDown()) {
            return true;
        } else if (!source.is(DamageTypeTags.IS_FIRE)
            && !source.is(DamageTypeTags.IS_LIGHTNING)
            && !source.is(DamageTypeTags.IS_FALL)
            && !source.is(DamageTypeTags.IS_DROWNING)
            && !source.is(DamageTypeTags.IS_FREEZING)
            && !source.is(DamageTypes.MAGIC)
            && !source.is(DamageTypes.INDIRECT_MAGIC)
            && !source.is(DamageTypes.WITHER)
            && !source.is(DamageTypes.DRAGON_BREATH)) {
            Entity by = source.getEntity();
            Entity direct = source.getDirectEntity();
            if (by instanceof TripodEntity || direct instanceof TripodEntity) {
                return true;
            } else {
                return by == null && direct == null && !source.is(DamageTypeTags.IS_EXPLOSION) ? true : super.isInvulnerableTo(source);
            }
        } else {
            return true;
        }
    }

    public boolean canBeAffected(MobEffectInstance effect) {
        return false;
    }

    public boolean fireImmune() {
        return true;
    }

    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide) {
            Shield.struck(this, source);
        }

        return super.hurt(source, amount);
    }

    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Invader", !personal() && this.invader);
        if (personal()) {
            if (scanner.busy()) tag.putDouble("ScannerStandingY", scanner.standingY());
            tag.putBoolean("PersonalTripod", true);
            tag.putBoolean("LampsOff", !lampsOn());
            tag.putBoolean("ShieldOff", !shieldEnabled());
            tag.putString("TripodMode", control.mode().name());
            tag.putLong("TripodOrder", order);
            if (ownerUUID() != null) tag.putUUID("OwnerUUID", ownerUUID());
            if (deploying && standby() && !dying()) saveDeployment(tag);
            if (placed) {
                for (int i = 0; i < 3; i++) {
                    tag.putDouble("LegX" + i, planted[i].x);
                    tag.putDouble("LegY" + i, planted[i].y);
                    tag.putDouble("LegZ" + i, planted[i].z);
                }
            }
        }
        tag.putBoolean("SawNight", this.sawNight);
        tag.putLong("LeaveAt", this.leaveAt);
        if (this.brain.podIn() > 0) {
            tag.putInt("PodIn", this.brain.podIn());
        }

        this.harvest.save(tag);
        tag.putLong("CameAt", this.cameAt);
        if (this.shieldDown()) {
            tag.putInt("ShieldDownFor", this.shieldDownFor());
        }

        if (this.dying()) {
            tag.putInt("DyingFor", (int)(this.level().getGameTime() - ((Integer)this.entityData.get(DATA_DYING_AT)).intValue()));
            tag.putFloat("Fall", (Float)this.entityData.get(DATA_FALL));
            tag.putBoolean("WreckSearched", this.wreckSearched);

            for (int i = 0; i < 3; i++) {
                Vector3f f = (Vector3f)this.entityData.get(DATA_FOOT[i]);
                tag.putFloat("WreckFoot" + i + "x", f.x);
                tag.putFloat("WreckFoot" + i + "y", f.y);
                tag.putFloat("WreckFoot" + i + "z", f.z);
            }
        }

        if (this.brain.prowlFor != null) {
            tag.putUUID("ProwlFor", this.brain.prowlFor);
        }
    }

    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        control = new TripodControl(tag.getBoolean("PersonalTripod"),
            tag.hasUUID("OwnerUUID") ? tag.getUUID("OwnerUUID") : null, tag.getString("TripodMode"));
        order = tag.getLong("TripodOrder");
        setLamps(!personal() || !tag.getBoolean("LampsOff"));
        setShieldEnabled(!personal() || !tag.getBoolean("ShieldOff"));
        this.invader = !personal() && tag.getBoolean("Invader");
        // The cable is transient. A reloaded personal tripod starts at its planted standing height.
        if (personal() && tag.contains("ScannerStandingY")) setPos(getX(), tag.getDouble("ScannerStandingY"), getZ());
        if (personal() && tag.contains("LegZ2")) {
            for (int i = 0; i < 3; i++) {
                planted[i] = target[i] = new Vec3(tag.getDouble("LegX" + i), tag.getDouble("LegY" + i), tag.getDouble("LegZ" + i));
                sync(i);
            }
            placed = true;
            if (standby() && tag.contains("StandbyDeployment", 10)) {
                resumeDeployment(tag.getCompound("StandbyDeployment"));
            }
        }
        this.sawNight = tag.getBoolean("SawNight");
        this.leaveAt = tag.getLong("LeaveAt");
        this.brain.podIn(tag.getInt("PodIn"));
        this.harvest.load(tag);
        this.cameAt = tag.contains("CameAt") ? tag.getLong("CameAt") : -1L;
        if (tag.contains("ShieldDownFor")) {
            this.setShieldDownUntil(this.level().getGameTime() + tag.getInt("ShieldDownFor"));
        }

        if (tag.contains("DyingFor")) {
            this.entityData.set(DATA_DYING_AT, (int)(this.level().getGameTime() - tag.getInt("DyingFor")));
            this.entityData.set(DATA_FALL, tag.getFloat("Fall"));
            this.wreckSearched = tag.getBoolean("WreckSearched");

            for (int i = 0; i < 3; i++) {
                if (tag.contains("WreckFoot" + i + "x")) {
                    Vector3f f = new Vector3f(tag.getFloat("WreckFoot" + i + "x"), tag.getFloat("WreckFoot" + i + "y"), tag.getFloat("WreckFoot" + i + "z"));
                    this.entityData.set(DATA_FOOT[i], f);
                    this.planted[i] = this.target[i] = new Vec3(f.x, f.y, f.z);
                }
            }
        }

        if (autonomous() && tag.hasUUID("ProwlFor") && !protects(tag.getUUID("ProwlFor"))) {
            this.brain.prowlFor = tag.getUUID("ProwlFor");
        }
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return !personal() && super.shouldDespawnInPeaceful();
    }

    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    public AABB getBoundingBoxForCulling() {
        Vec3 h = this.hullCenter().add(0.0, this.bodyLift(), 0.0);
        double r = 72.0;
        double low = h.y - 30.0;
        AABB box = new AABB(h.x - r, h.y - 30.0, h.z - r, h.x + r, h.y + 50.0, h.z + r);

        for (int i = 0; i < 3; i++) {
            Vec3 f = this.level().isClientSide ? this.syncedFoot(i) : this.planted[i];
            if (f != null && f.lengthSqr() != 0.0) {
                box = box.minmax(new AABB(f, f).inflate(8.0));
                low = Math.min(low, f.y - 4.0);
            }
        }

        return box.minmax(new AABB(h.x - 24.0, low, h.z - 24.0, h.x + 24.0, h.y, h.z + 24.0));
    }

    public boolean shouldRenderAtSqrDistance(double distance) {
        double max = 512.0 * getViewScale();
        return distance < max * max;
    }

    protected SoundEvent getAmbientSound() {
        return null;
    }

    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.IRON_GOLEM_HURT;
    }

    protected SoundEvent getDeathSound() {
        return SoundEvents.IRON_GOLEM_DEATH;
    }

    public float getVoicePitch() {
        return 0.4F;
    }
}
