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
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class LinkBuffers {
    private static boolean broken;
    private static boolean running;
    private static RenderType type;
    private static ShaderInstance shader;
    private static Vector3f[] lights;
    private static final Vector3f L0 = new Vector3f();
    private static final Vector3f L1 = new Vector3f();
    private static final Vector3f T = new Vector3f();
    private static final Matrix4f VIEW = new Matrix4f();
    private static final Matrix4f MV = new Matrix4f();
    private static final Matrix3f TURN = new Matrix3f();
    private static VertexBuffer bound;
    private static final Map<LinkBuffers.Key, VertexBuffer> BUILT = new HashMap<>();
    private static final double STEP = Math.log(1.02);

    private LinkBuffers() {
    }

    static boolean enabled() {
        return !broken && TripodRenderer.useHoodBuffer && !Shaders.active();
    }

    static boolean begin(RenderType t) {
        if (running) {
            end();
        }

        if (!enabled()) {
            return false;
        } else {
            try {
                Vector3f[] l = HoodBuffer.lights();
                if (l == null) {
                    return false;
                } else {
                    t.setupRenderState();
                    ShaderInstance s = RenderSystem.getShader();
                    if (s == null) {
                        t.clearRenderState();
                        return false;
                    } else {
                        VIEW.set(RenderSystem.getModelViewMatrix());
                        s.setDefaultUniforms(Mode.QUADS, VIEW, RenderSystem.getProjectionMatrix(), Minecraft.getInstance().getWindow());
                        s.apply();
                        type = t;
                        shader = s;
                        lights = l;
                        L0.set(l[0]);
                        L1.set(l[1]);
                        bound = null;
                        running = true;
                        return true;
                    }
                }
            } catch (Throwable var3) {
                fail(var3);
                return false;
            }
        }
    }

    static boolean running() {
        return running;
    }

    private static float stepped(float s) {
        return (float)Math.exp(Math.round(Math.log(s) / STEP) * STEP);
    }

    static boolean draw(MeshModel.Part part, float sx, float sy, float sz, Pose pose, int light, int overlay) {
        return draw(part, sx, sy, sz, pose, light, overlay, false);
    }

    static boolean draw(MeshModel.Part part, float sx, float sy, float sz, Pose pose, int light, int overlay, boolean shaded) {
        if (running && sx > 0.001F && sy > 0.001F && sz > 0.001F) {
            try {
                float bx = stepped(sx);
                float by = stepped(sy);
                float bz = stepped(sz);
                LinkBuffers.Key key = new LinkBuffers.Key(part, bx, by, bz, light, overlay, shaded);
                VertexBuffer vbo = BUILT.get(key);
                if (vbo == null) {
                    if (BUILT.size() > 400) {
                        clearBuilt();
                    }

                    vbo = build(part, bx, by, bz, light, overlay, shaded);
                    BUILT.put(key, vbo);
                    bound = null;
                }

                TURN.set(pose.normal());
                float size = (float)Math.sqrt(TURN.m00 * TURN.m00 + TURN.m01 * TURN.m01 + TURN.m02 * TURN.m02);
                TURN.scale(1.0F / size).transpose();
                if (shader.LIGHT0_DIRECTION != null) {
                    shader.LIGHT0_DIRECTION.set(T.set(L0).mul(TURN).normalize());
                    shader.LIGHT0_DIRECTION.upload();
                }

                if (shader.LIGHT1_DIRECTION != null) {
                    shader.LIGHT1_DIRECTION.set(T.set(L1).mul(TURN).normalize());
                    shader.LIGHT1_DIRECTION.upload();
                }

                MV.set(VIEW).mul(pose.pose());
                MV.scale(sx / bx, sy / by, sz / bz);
                if (shader.MODEL_VIEW_MATRIX != null) {
                    shader.MODEL_VIEW_MATRIX.set(MV);
                    shader.MODEL_VIEW_MATRIX.upload();
                }

                if (bound != vbo) {
                    vbo.bind();
                    bound = vbo;
                }

                vbo.draw();
                return true;
            } catch (Throwable var14) {
                fail(var14);
                return false;
            }
        } else {
            return false;
        }
    }

    static void end() {
        if (running) {
            running = false;

            try {
                VertexBuffer.unbind();
                bound = null;
                if (shader.LIGHT0_DIRECTION != null) {
                    shader.LIGHT0_DIRECTION.set(L0);
                }

                if (shader.LIGHT1_DIRECTION != null) {
                    shader.LIGHT1_DIRECTION.set(L1);
                }

                lights[0].set(L0);
                lights[1].set(L1);
                shader.clear();
                type.clearRenderState();
            } catch (Throwable var1) {
                fail(var1);
            }
        }
    }

    private static VertexBuffer build(MeshModel.Part part, float sx, float sy, float sz, int light, int overlay, boolean shaded) {
        PoseStack at = new PoseStack();
        at.scale(sx, sy, sz);
        VertexBuffer vbo = new VertexBuffer(Usage.STATIC);
        boolean cull = MeshModel.cullBack;
        MeshModel.cullBack = false;

        try {
            ByteBufferBuilder bytes = new ByteBufferBuilder(part.quads.length * DefaultVertexFormat.NEW_ENTITY.getVertexSize() + 64);

            try {
                BufferBuilder bb = new BufferBuilder(bytes, Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
                if (shaded) {
                    part.drawShaded(at.last(), bb, light, overlay);
                } else {
                    part.draw(at.last(), bb, light, overlay, -1);
                }

                vbo.bind();
                vbo.upload(bb.buildOrThrow());
            } catch (Throwable var18) {
                try {
                    bytes.close();
                } catch (Throwable var17) {
                    var18.addSuppressed(var17);
                }

                throw var18;
            }

            bytes.close();
        } finally {
            MeshModel.cullBack = cull;
        }

        return vbo;
    }

    private static void clearBuilt() {
        for (VertexBuffer v : BUILT.values()) {
            v.close();
        }

        BUILT.clear();
    }

    private static void fail(Throwable t) {
        broken = true;
        LogUtils.getLogger().warn("Tripode: the legs can't be kept on the graphics card here ({}); drawn the ordinary way", t.toString());
        if (running) {
            running = false;

            try {
                VertexBuffer.unbind();
                shader.clear();
                type.clearRenderState();
            } catch (Throwable var2) {
            }
        }
    }

    private record Key(MeshModel.Part part, float sx, float sy, float sz, int light, int overlay, boolean shaded) {
    }
}
