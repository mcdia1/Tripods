package com.dadjo.tripode.client;

import com.dadjo.tripode.TripodeConfig;
import com.dadjo.tripode.item.FlashlightItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

@EventBusSubscriber(
    modid = "tripode",
    value = {Dist.CLIENT}
)
public final class FlashlightClient {
    public static final IClientItemExtensions EXTENSIONS = new IClientItemExtensions() {
        public ArmPose getArmPose(LivingEntity holder, InteractionHand hand, ItemStack stack) {
            return FlashlightItem.isOn(stack) ? ArmPose.CROSSBOW_HOLD : null;
        }
    };
    private static final LampBeam BEAM = new LampBeam(
        32.0F, (float)Math.atan(0.36), 0.0F, 4.25F, (float)Math.toRadians(12.0), (float)Math.toRadians(21.0), 0.14F, 0.04F
    );
    private static final float R = 1.2F;
    private static final float G = 1.14F;
    private static final float B = 1.0200001F;

    private FlashlightClient() {
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() == Stage.AFTER_ENTITIES) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null && !TripodeConfig.classicLight()) {
                float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
                Vec3 cam = event.getCamera().getPosition();

                for (Player p : mc.level.players()) {
                    InteractionHand hand = FlashlightItem.litHand(p);
                    if (hand != null && !p.isSpectator() && p.isAlive() && (!VisionClient.alone() || p == mc.player) && !(p.distanceToSqr(cam) > 25600.0)) {
                        Vec3 base = p.getEyePosition(pt);
                        Vec3 look = p.getViewVector(pt);
                        Vec3 glass = p == mc.player ? base : FlashlightItem.glass(p, hand, base, look);
                        look = FlashlightItem.aim(p, base, look, glass);
                        LambentLamps.spot(p, -1 - p.getId(), BEAM, glass, look, 1.0, 1.2F, 1.14F, 1.0200001F, true);
                    }
                }
            }
        }
    }
}
