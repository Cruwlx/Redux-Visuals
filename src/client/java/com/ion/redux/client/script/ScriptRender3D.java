package com.ion.redux.client.script;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.ion.redux.client.core.event.impl.EventRender3D;
import com.ion.redux.client.render.Render3DUtils;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;

public final class ScriptRender3D {
    private ScriptRender3D() {
    }

    public static void execute(EventRender3D event, JsonArray commands) {
        if (commands == null || commands.isEmpty()) {
            return;
        }
        Vec3 cam = event.cameraPos();
        Minecraft mc = Minecraft.getInstance();

        for (int i = 0; i < commands.size(); i++) {
            JsonElement el = commands.get(i);
            if (!el.isJsonArray()) {
                continue;
            }
            JsonArray cmd = el.getAsJsonArray();
            if (cmd.isEmpty()) {
                continue;
            }
            String op = cmd.get(0).getAsString();
            switch (op) {
                case "l" -> {
                    if (cmd.size() >= 11) {
                        Render3DUtils.drawLine(
                                d(cmd, 1), d(cmd, 2), d(cmd, 3),
                                d(cmd, 4), d(cmd, 5), d(cmd, 6),
                                iv(cmd, 7), iv(cmd, 8), f(cmd, 9), iv(cmd, 10) != 0
                        );
                    }
                }
                case "bx" -> {
                    if (cmd.size() >= 11) {
                        double x0 = d(cmd, 1), y0 = d(cmd, 2), z0 = d(cmd, 3);
                        double x1 = d(cmd, 4), y1 = d(cmd, 5), z1 = d(cmd, 6);
                        int fill = iv(cmd, 7);
                        int outline = iv(cmd, 8);
                        float w = f(cmd, 9);
                        boolean add = iv(cmd, 10) != 0;
                        if ((fill >>> 24) != 0) {
                            Render3DUtils.drawFilledBox(x0, y0, z0, x1, y1, z1, fill, add);
                        }
                        if ((outline >>> 24) != 0 && w > 0.01F) {
                            Render3DUtils.drawBoxOutline(x0, y0, z0, x1, y1, z1, outline, w, add);
                        }
                    }
                }
                case "fb" -> {
                    if (cmd.size() >= 9) {
                        Render3DUtils.drawFilledBox(
                                d(cmd, 1), d(cmd, 2), d(cmd, 3),
                                d(cmd, 4), d(cmd, 5), d(cmd, 6),
                                iv(cmd, 7), iv(cmd, 8) != 0
                        );
                    }
                }
                case "bo" -> {
                    if (cmd.size() >= 10) {
                        Render3DUtils.drawBoxOutline(
                                d(cmd, 1), d(cmd, 2), d(cmd, 3),
                                d(cmd, 4), d(cmd, 5), d(cmd, 6),
                                iv(cmd, 7), f(cmd, 8), iv(cmd, 9) != 0
                        );
                    }
                }
                case "tr" -> {
                    if (cmd.size() >= 14) {
                        Render3DUtils.drawTriangle(
                                d(cmd, 1), d(cmd, 2), d(cmd, 3),
                                d(cmd, 4), d(cmd, 5), d(cmd, 6),
                                d(cmd, 7), d(cmd, 8), d(cmd, 9),
                                iv(cmd, 10), iv(cmd, 11), iv(cmd, 12),
                                iv(cmd, 13) != 0
                        );
                    }
                }
                case "q" -> {
                    if (cmd.size() >= 18) {
                        Render3DUtils.drawQuad(
                                d(cmd, 1), d(cmd, 2), d(cmd, 3),
                                d(cmd, 4), d(cmd, 5), d(cmd, 6),
                                d(cmd, 7), d(cmd, 8), d(cmd, 9),
                                d(cmd, 10), d(cmd, 11), d(cmd, 12),
                                iv(cmd, 13), iv(cmd, 14), iv(cmd, 15), iv(cmd, 16),
                                iv(cmd, 17) != 0
                        );
                    }
                }
                case "ci" -> {
                    if (cmd.size() >= 12) {
                        Vec3 center = new Vec3(d(cmd, 1), d(cmd, 2), d(cmd, 3));
                        Vec3 normal = new Vec3(d(cmd, 4), d(cmd, 5), d(cmd, 6));
                        Render3DUtils.drawCircleOutline(center, normal, f(cmd, 7), Math.clamp(iv(cmd, 8), 6, 128),
                                iv(cmd, 9), f(cmd, 10), iv(cmd, 11) != 0);
                    }
                }
                case "fc" -> {
                    if (cmd.size() >= 12) {
                        Vec3 center = new Vec3(d(cmd, 1), d(cmd, 2), d(cmd, 3));
                        Vec3 normal = new Vec3(d(cmd, 4), d(cmd, 5), d(cmd, 6));
                        Render3DUtils.drawFilledCircle(center, normal, f(cmd, 7), Math.clamp(iv(cmd, 8), 6, 128),
                                iv(cmd, 9), iv(cmd, 10), iv(cmd, 11) != 0);
                    }
                }
                case "rg" -> {
                    if (cmd.size() >= 13) {
                        Vec3 center = new Vec3(d(cmd, 1), d(cmd, 2), d(cmd, 3));
                        Vec3 normal = new Vec3(d(cmd, 4), d(cmd, 5), d(cmd, 6));
                        Render3DUtils.drawRing(center, normal, f(cmd, 7), f(cmd, 8), Math.clamp(iv(cmd, 9), 6, 128),
                                iv(cmd, 10), iv(cmd, 11), iv(cmd, 12) != 0);
                    }
                }
                case "gw" -> {
                    if (cmd.size() >= 8) {
                        Identifier glow = Render3DUtils.resolveGlowTexture();
                        if (glow != null) {
                            Render3DUtils.drawTexturedBillboard(glow, d(cmd, 1), d(cmd, 2), d(cmd, 3),
                                    f(cmd, 4), f(cmd, 5), iv(cmd, 6), iv(cmd, 7) != 0);
                        }
                    }
                }
                case "tx" -> {
                    if (cmd.size() >= 10) {
                        String text = cmd.get(1).getAsString();
                        if (!text.isEmpty()) {
                            drawWorldText(
                                    event, mc, cam, text,
                                    d(cmd, 2), d(cmd, 3), d(cmd, 4),
                                    iv(cmd, 5), f(cmd, 6),
                                    iv(cmd, 7) != 0, iv(cmd, 9)
                            );
                        }
                    }
                }
                default -> {
                }
            }
        }
    }

    private static void drawWorldText(EventRender3D event, Minecraft mc, Vec3 cam, String text,
                                      double wx, double wy, double wz,
                                      int color, float scale,
                                      boolean shadow, int background) {
        if ((color >>> 24) == 0 || scale <= 0.001F || mc.font == null) {
            return;
        }
        PoseStack ps = event.poseStack();
        ps.pushPose();
        try {
            ps.translate(wx - cam.x, wy - cam.y, wz - cam.z);
            ps.rotate(event.camera().orientation);
            float s = 0.025F * scale;
            ps.scale(s, -s, s);
            FormattedCharSequence seq = Component.literal(text).getVisualOrderText();
            float halfW = mc.font.width(seq) * 0.5F;
            // Depth test is permanently enforced (Font.DisplayMode.NORMAL) for all script 3D text
            event.collector().submitText(ps, -halfW, -mc.font.lineHeight * 0.5F, seq,
                    shadow, Font.DisplayMode.NORMAL, 0x00F000F0, color, background, 0);
        } finally {
            ps.popPose();
        }
    }

    private static double d(JsonArray arr, int idx) {
        return arr.get(idx).getAsDouble();
    }

    private static float f(JsonArray arr, int idx) {
        return arr.get(idx).getAsFloat();
    }

    private static int iv(JsonArray arr, int idx) {
        return arr.get(idx).getAsInt();
    }
}
