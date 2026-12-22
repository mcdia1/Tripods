package com.dadjo.tripode.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.blaze3d.vertex.VertexBuffer.Usage;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import com.mojang.logging.LogUtils;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class HoodBuffer {
    private static boolean broken;
    private static final Map<MeshModel.Part, HoodBuffer.Built> BUILT = new IdentityHashMap<>();
    private static Field lightsField;

    private HoodBuffer() {
    }

    static boolean draw(MeshModel.Part part, Pose pose, RenderType type, int light, int overlay) {
        if (!broken && !Shaders.active()) {
            try {
                HoodBuffer.Built b = BUILT.computeIfAbsent(part, k -> new HoodBuffer.Built());
                if (b.vbo == null || b.light != light || b.overlay != overlay) {
                    build(part, b, light, overlay);
                }

                Vector3f[] lights = lights();
                if (lights == null) {
                    return false;
                } else {
                    type.setupRenderState();
                    ShaderInstance shader = RenderSystem.getShader();
                    if (shader == null) {
                        type.clearRenderState();
                        return false;
                    } else {
                        Vector3f l0 = new Vector3f(lights[0]);
                        Vector3f l1 = new Vector3f(lights[1]);
                        Matrix3f turn = new Matrix3f(pose.normal());
                        float size = (float)Math.sqrt(turn.m00 * turn.m00 + turn.m01 * turn.m01 + turn.m02 * turn.m02);
                        turn.scale(1.0F / size).transpose();
                        lights[0].set(new Vector3f(l0).mul(turn).normalize());
                        lights[1].set(new Vector3f(l1).mul(turn).normalize());
                        Matrix4f view = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose.pose());
                        b.vbo.bind();
                        b.vbo.drawWithShader(view, RenderSystem.getProjectionMatrix(), shader);
                        VertexBuffer.unbind();
                        lights[0].set(l0);
                        lights[1].set(l1);
                        type.clearRenderState();
                        return true;
                    }
                }
            } catch (Throwable var13) {
                broken = true;
                LogUtils.getLogger().warn("Tripode: the hood can't be kept on the graphics card here ({}); drawn the ordinary way", var13.toString());
                return false;
            }
        } else {
            return false;
        }
    }

    private static void build(MeshModel.Part part, HoodBuffer.Built b, int light, int overlay) {
        Pose same = new PoseStack().last();
        if (b.vbo == null) {
            b.vbo = new VertexBuffer(Usage.STATIC);
        }

        ByteBufferBuilder bytes = new ByteBufferBuilder(part.quads.length * DefaultVertexFormat.NEW_ENTITY.getVertexSize() + 64);

        try {
            BufferBuilder bb = new BufferBuilder(bytes, Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
            part.drawShaded(same, bb, light, overlay);
            b.vbo.bind();
            b.vbo.upload(bb.buildOrThrow());
            VertexBuffer.unbind();
        } catch (Throwable var9) {
            try {
                bytes.close();
            } catch (Throwable var8) {
                var9.addSuppressed(var8);
            }

            throw var9;
        }

        bytes.close();
        b.light = light;
        b.overlay = overlay;
    }

    static Vector3f[] lights() throws ReflectiveOperationException {
        if (lightsField == null) {
            for (Field f : RenderSystem.class.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) && f.getType() == Vector3f[].class) {
                    f.setAccessible(true);
                    lightsField = f;
                    break;
                }
            }

            if (lightsField == null) {
                throw new NoSuchFieldException("RenderSystem light directions");
            }
        }

        Vector3f[] l = (Vector3f[])lightsField.get(null);
        return l != null && l.length >= 2 ? l : null;
    }

    private static final class Built {
        VertexBuffer vbo;
        int light = Integer.MIN_VALUE;
        int overlay;
    }
}
