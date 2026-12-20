package com.ion.redux.client.render;

import com.ion.redux.client.gui.MenuBackgroundRenderer;
import com.ion.redux.client.render.arc.Arc;
import com.ion.redux.client.render.arc.ArcPipeline;
import com.ion.redux.client.render.blur.Blur;
import com.ion.redux.client.render.blur.BlurPipelines;
import com.ion.redux.client.render.blur.BlurType;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.color.Gradient;
import com.ion.redux.client.render.glass.LiquidGlass;
import com.ion.redux.client.render.glass.LiquidGlassPipeline;
import com.ion.redux.client.render.head.PlayerHead;
import com.ion.redux.client.render.head.PlayerHeadPipeline;
import com.ion.redux.client.render.image.Image;
import com.ion.redux.client.render.image.ImageAsset;
import com.ion.redux.client.render.image.ImagePipeline;
import com.ion.redux.client.render.image.Images;
import com.ion.redux.client.render.outline.Outline;
import com.ion.redux.client.render.outline.OutlinePipeline;
import com.ion.redux.client.render.rounded.RoundedRect;
import com.ion.redux.client.render.rounded.RoundedRectPipeline;
import com.ion.redux.client.render.shadow.Shadow;
import com.ion.redux.client.render.shadow.ShadowPipeline;
import com.ion.redux.client.render.sky.SkyShaderRenderer;
import com.ion.redux.client.render.text.Text;
import com.ion.redux.client.render.text.TextPipeline;
import com.ion.redux.client.render.text.font.Fonts;
import com.ion.redux.client.render.text.font.MsdfFont;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.Identifier;

public final class Render2DUtils {
    private Render2DUtils() {
    }

    public static void init() {
        RoundedRectPipeline.init();
        OutlinePipeline.init();
        ArcPipeline.init();
        ImagePipeline.init();
        Images.init();
        PlayerHeadPipeline.init();
        ShadowPipeline.init();
        BlurPipelines.init();
        LiquidGlassPipeline.init();
        SkyShaderRenderer.init();
        MenuBackgroundRenderer.init();
        TextPipeline.init();
        Fonts.init();
    }

    public static float width() {
        return DisplayUtil.width();
    }

    public static float height() {
        return DisplayUtil.height();
    }

    public static void flush() {
        DisplayUtil.flush();
    }

    public static void nextStratum(GuiGraphicsExtractor graphics) {
        DisplayUtil.nextStratum(graphics);
    }

    public static RoundedRect rect(float x, float y, float width, float height) {
        return RoundedRect.of(x, y, width, height);
    }

    public static Outline outline(float x, float y, float width, float height) {
        return Outline.of(x, y, width, height);
    }

    public static Arc arc(float centerX, float centerY, float radius) {
        return Arc.of(centerX, centerY, radius);
    }

    public static Blur blur(float x, float y, float width, float height) {
        return Blur.of(x, y, width, height);
    }

    public static LiquidGlass glass(float x, float y, float width, float height) {
        return LiquidGlass.of(x, y, width, height);
    }

    public static Shadow shadow(float x, float y, float width, float height) {
        return Shadow.of(x, y, width, height);
    }

    public static Text text(String text) {
        return Text.of(text);
    }

    public static Text text(MsdfFont font, String text, float x, float y, float size) {
        return Text.of(font, text, x, y, size);
    }

    public static Image image(Identifier texture, float x, float y, float width, float height) {
        return Image.of(texture, x, y, width, height);
    }

    public static Image image(ImageAsset asset, float x, float y, float width, float height) {
        return Image.of(asset, x, y, width, height);
    }

    public static PlayerHead head(float x, float y, float size) {
        return PlayerHead.of(x, y, size);
    }

    public static void drawRect(GuiGraphicsExtractor graphics, float x, float y, float width, float height, int color) {
        RoundedRect.of(x, y, width, height).color(color).render(graphics);
    }

    public static void drawRect(GuiGraphicsExtractor graphics, float x, float y, float width, float height, Color color) {
        drawRect(graphics, x, y, width, height, color.argb());
    }

    public static void drawRoundedRect(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float radius, int color) {
        RoundedRect.of(x, y, width, height).radius(radius).color(color).render(graphics);
    }

    public static void drawRoundedRect(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float radius, Color color) {
        drawRoundedRect(graphics, x, y, width, height, radius, color.argb());
    }

    public static void drawRoundedRect(GuiGraphicsExtractor graphics, float x, float y, float width, float height,
                                       float topLeft, float topRight, float bottomRight, float bottomLeft, int color) {
        RoundedRect.of(x, y, width, height).radius(topLeft, topRight, bottomRight, bottomLeft).color(color).render(graphics);
    }

    public static void drawRoundedRect(GuiGraphicsExtractor graphics, float x, float y, float width, float height,
                                       float topLeft, float topRight, float bottomRight, float bottomLeft, Color color) {
        drawRoundedRect(graphics, x, y, width, height, topLeft, topRight, bottomRight, bottomLeft, color.argb());
    }

    public static void drawRoundedRectVertical(GuiGraphicsExtractor graphics, float x, float y, float width, float height,
                                               float radius, int topColor, int bottomColor) {
        RoundedRect.of(x, y, width, height).radius(radius).verticalGradient(topColor, bottomColor).render(graphics);
    }

    public static void drawRoundedRectVertical(GuiGraphicsExtractor graphics, float x, float y, float width, float height,
                                               float radius, Color topColor, Color bottomColor) {
        drawRoundedRectVertical(graphics, x, y, width, height, radius, topColor.argb(), bottomColor.argb());
    }

    public static void drawRoundedRectHorizontal(GuiGraphicsExtractor graphics, float x, float y, float width, float height,
                                                 float radius, int leftColor, int rightColor) {
        RoundedRect.of(x, y, width, height).radius(radius).horizontalGradient(leftColor, rightColor).render(graphics);
    }

    public static void drawRoundedRectHorizontal(GuiGraphicsExtractor graphics, float x, float y, float width, float height,
                                                 float radius, Color leftColor, Color rightColor) {
        drawRoundedRectHorizontal(graphics, x, y, width, height, radius, leftColor.argb(), rightColor.argb());
    }

    public static void drawRoundedRectGradient(GuiGraphicsExtractor graphics, float x, float y, float width, float height,
                                               float radius, int topLeft, int topRight, int bottomRight, int bottomLeft) {
        RoundedRect.of(x, y, width, height).radius(radius).corners(topLeft, topRight, bottomRight, bottomLeft).render(graphics);
    }

    public static void drawRoundedRectGradient(GuiGraphicsExtractor graphics, float x, float y, float width, float height,
                                               float radius, Color topLeft, Color topRight, Color bottomRight, Color bottomLeft) {
        drawRoundedRectGradient(graphics, x, y, width, height, radius, topLeft.argb(), topRight.argb(), bottomRight.argb(), bottomLeft.argb());
    }

    public static void drawCircle(GuiGraphicsExtractor graphics, float centerX, float centerY, float radius, int color) {
        float diameter = radius * 2.0F;
        RoundedRect.of(centerX - radius, centerY - radius, diameter, diameter).radius(radius).color(color).render(graphics);
    }

    public static void drawCircle(GuiGraphicsExtractor graphics, float centerX, float centerY, float radius, Color color) {
        drawCircle(graphics, centerX, centerY, radius, color.argb());
    }

    public static void drawOutline(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float thickness, int color) {
        Outline.of(x, y, width, height).thickness(thickness).color(color).render(graphics);
    }

    public static void drawOutline(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float thickness, Color color) {
        drawOutline(graphics, x, y, width, height, thickness, color.argb());
    }

    public static void drawRoundedOutline(GuiGraphicsExtractor graphics, float x, float y, float width, float height,
                                          float radius, float thickness, int color) {
        Outline.of(x, y, width, height).radius(radius).thickness(thickness).color(color).render(graphics);
    }

    public static void drawRoundedOutline(GuiGraphicsExtractor graphics, float x, float y, float width, float height,
                                          float radius, float thickness, Color color) {
        drawRoundedOutline(graphics, x, y, width, height, radius, thickness, color.argb());
    }

    public static void drawRoundedOutline(GuiGraphicsExtractor graphics, float x, float y, float width, float height,
                                          float topLeft, float topRight, float bottomRight, float bottomLeft,
                                          float thickness, int color) {
        Outline.of(x, y, width, height).radius(topLeft, topRight, bottomRight, bottomLeft).thickness(thickness).color(color).render(graphics);
    }

    public static void drawRoundedOutline(GuiGraphicsExtractor graphics, float x, float y, float width, float height,
                                          float topLeft, float topRight, float bottomRight, float bottomLeft,
                                          float thickness, Color color) {
        drawRoundedOutline(graphics, x, y, width, height, topLeft, topRight, bottomRight, bottomLeft, thickness, color.argb());
    }

    public static void drawRoundedOutlineVertical(GuiGraphicsExtractor graphics, float x, float y, float width, float height,
                                                  float radius, float thickness, int topColor, int bottomColor) {
        Outline.of(x, y, width, height).radius(radius).thickness(thickness).verticalGradient(topColor, bottomColor).render(graphics);
    }

    public static void drawRoundedOutlineVertical(GuiGraphicsExtractor graphics, float x, float y, float width, float height,
                                                  float radius, float thickness, Color topColor, Color bottomColor) {
        drawRoundedOutlineVertical(graphics, x, y, width, height, radius, thickness, topColor.argb(), bottomColor.argb());
    }

    public static void drawRoundedOutlineHorizontal(GuiGraphicsExtractor graphics, float x, float y, float width, float height,
                                                    float radius, float thickness, int leftColor, int rightColor) {
        Outline.of(x, y, width, height).radius(radius).thickness(thickness).horizontalGradient(leftColor, rightColor).render(graphics);
    }

    public static void drawRoundedOutlineHorizontal(GuiGraphicsExtractor graphics, float x, float y, float width, float height,
                                                    float radius, float thickness, Color leftColor, Color rightColor) {
        drawRoundedOutlineHorizontal(graphics, x, y, width, height, radius, thickness, leftColor.argb(), rightColor.argb());
    }

    public static void drawCircleOutline(GuiGraphicsExtractor graphics, float centerX, float centerY, float radius, float thickness, int color) {
        float diameter = radius * 2.0F;
        Outline.of(centerX - radius, centerY - radius, diameter, diameter).radius(radius).thickness(thickness).color(color).render(graphics);
    }

    public static void drawCircleOutline(GuiGraphicsExtractor graphics, float centerX, float centerY, float radius, float thickness, Color color) {
        drawCircleOutline(graphics, centerX, centerY, radius, thickness, color.argb());
    }

    public static void drawArc(GuiGraphicsExtractor graphics, float centerX, float centerY, float radius,
                               float thickness, float progress, int color) {
        Arc.of(centerX, centerY, radius).thickness(thickness).progress(progress).color(color).render(graphics);
    }

    public static void drawArc(GuiGraphicsExtractor graphics, float centerX, float centerY, float radius,
                               float thickness, float progress, Color color) {
        drawArc(graphics, centerX, centerY, radius, thickness, progress, color.argb());
    }

    public static void drawBlur(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float radius, int strength) {
        Blur.of(x, y, width, height).radius(radius).strength(strength).render(graphics);
    }

    public static void drawBlur(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float radius, int strength, int tint) {
        Blur.of(x, y, width, height).radius(radius).strength(strength).tint(tint).render(graphics);
    }

    public static void drawBlur(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float radius, int strength, Color tint) {
        drawBlur(graphics, x, y, width, height, radius, strength, tint.argb());
    }

    public static void drawBlur(GuiGraphicsExtractor graphics, float x, float y, float width, float height,
                                float radius, BlurType type, int strength, int tint) {
        Blur.of(x, y, width, height).radius(radius).type(type).strength(strength).tint(tint).render(graphics);
    }

    public static void drawBlur(GuiGraphicsExtractor graphics, float x, float y, float width, float height,
                                float radius, BlurType type, int strength, Color tint) {
        drawBlur(graphics, x, y, width, height, radius, type, strength, tint.argb());
    }

    public static void drawShadow(GuiGraphicsExtractor graphics, float x, float y, float width, float height,
                                  float radius, float blur, int color) {
        Shadow.of(x, y, width, height).radius(radius).blur(blur).color(color).render(graphics);
    }

    public static void drawShadow(GuiGraphicsExtractor graphics, float x, float y, float width, float height,
                                  float radius, float blur, Color color) {
        drawShadow(graphics, x, y, width, height, radius, blur, color.argb());
    }

    public static void drawShadow(GuiGraphicsExtractor graphics, float x, float y, float width, float height,
                                  float radius, float blur, float spread, float offsetX, float offsetY, int color) {
        Shadow.of(x, y, width, height).radius(radius).blur(blur).spread(spread).offset(offsetX, offsetY).color(color).render(graphics);
    }

    public static void drawShadow(GuiGraphicsExtractor graphics, float x, float y, float width, float height,
                                  float radius, float blur, float spread, float offsetX, float offsetY, Color color) {
        drawShadow(graphics, x, y, width, height, radius, blur, spread, offsetX, offsetY, color.argb());
    }

    public static void drawText(GuiGraphicsExtractor graphics, String text, float x, float y, float size, int color) {
        drawText(graphics, Fonts.defaultFont(), text, x, y, size, color);
    }

    public static void drawText(GuiGraphicsExtractor graphics, String text, float x, float y, float size, Color color) {
        drawText(graphics, Fonts.defaultFont(), text, x, y, size, color.argb());
    }

    public static void drawText(GuiGraphicsExtractor graphics, MsdfFont font, String text, float x, float y, float size, int color) {
        Text.of(font, text, x, y, size).color(color).render(graphics);
    }

    public static void drawText(GuiGraphicsExtractor graphics, MsdfFont font, String text, float x, float y, float size, Color color) {
        drawText(graphics, font, text, x, y, size, color.argb());
    }

    public static void drawTextHorizontal(GuiGraphicsExtractor graphics, MsdfFont font, String text,
                                          float x, float y, float size, int leftColor, int rightColor) {
        Text.of(font, text, x, y, size).horizontalGradient(leftColor, rightColor).render(graphics);
    }

    public static void drawTextHorizontal(GuiGraphicsExtractor graphics, MsdfFont font, String text,
                                          float x, float y, float size, Color leftColor, Color rightColor) {
        drawTextHorizontal(graphics, font, text, x, y, size, leftColor.argb(), rightColor.argb());
    }

    public static void drawTextGradient(GuiGraphicsExtractor graphics, MsdfFont font, String text,
                                        float x, float y, float size, Gradient gradient) {
        Text.of(font, text, x, y, size).gradient(gradient).render(graphics);
    }

    public static void drawCenteredText(GuiGraphicsExtractor graphics, String text, float centerX, float centerY, float size, int color) {
        drawCenteredText(graphics, Fonts.defaultFont(), text, centerX, centerY, size, color);
    }

    public static void drawCenteredText(GuiGraphicsExtractor graphics, String text, float centerX, float centerY, float size, Color color) {
        drawCenteredText(graphics, Fonts.defaultFont(), text, centerX, centerY, size, color.argb());
    }

    public static void drawCenteredText(GuiGraphicsExtractor graphics, MsdfFont font, String text,
                                        float centerX, float centerY, float size, int color) {
        Text.of(font, text).size(size).centered(centerX, centerY).color(color).render(graphics);
    }

    public static void drawCenteredText(GuiGraphicsExtractor graphics, MsdfFont font, String text,
                                        float centerX, float centerY, float size, Color color) {
        drawCenteredText(graphics, font, text, centerX, centerY, size, color.argb());
    }

    public static float getTextWidth(String text, float size) {
        return getTextWidth(Fonts.defaultFont(), text, size);
    }

    public static float getTextWidth(MsdfFont font, String text, float size) {
        return Text.of(font, text).size(size).width();
    }

    public static float getTextHeight(String text, float size) {
        return getTextHeight(Fonts.defaultFont(), text, size);
    }

    public static float getTextHeight(MsdfFont font, String text, float size) {
        return Text.of(font, text).size(size).height();
    }

    public static void drawImage(GuiGraphicsExtractor graphics, Identifier texture, float x, float y, float width, float height) {
        Image.of(texture, x, y, width, height).render(graphics);
    }

    public static void drawImage(GuiGraphicsExtractor graphics, Identifier texture, float x, float y, float width, float height, int color) {
        Image.of(texture, x, y, width, height).color(color).render(graphics);
    }

    public static void drawImage(GuiGraphicsExtractor graphics, ImageAsset asset, float x, float y, float width, float height) {
        Image.of(asset, x, y, width, height).render(graphics);
    }

    public static void drawRoundedImage(GuiGraphicsExtractor graphics, Identifier texture, float x, float y, float width, float height, float radius) {
        Image.of(texture, x, y, width, height).radius(radius).render(graphics);
    }

    public static void drawRoundedImage(GuiGraphicsExtractor graphics, Identifier texture, float x, float y, float width, float height, float radius, int color) {
        Image.of(texture, x, y, width, height).radius(radius).color(color).render(graphics);
    }

    public static void drawRoundedImage(GuiGraphicsExtractor graphics, ImageAsset asset, float x, float y, float width, float height, float radius) {
        Image.of(asset, x, y, width, height).radius(radius).render(graphics);
    }

    public static void drawCircleImage(GuiGraphicsExtractor graphics, Identifier texture, float x, float y, float size) {
        Image.of(texture, x, y, size, size).circle().render(graphics);
    }

    public static void drawCircleImage(GuiGraphicsExtractor graphics, ImageAsset asset, float x, float y, float size) {
        Image.of(asset, x, y, size, size).circle().render(graphics);
    }

    public static void drawHead(GuiGraphicsExtractor graphics, float x, float y, float size) {
        PlayerHead.of(x, y, size).render(graphics);
    }

    public static void drawRoundedHead(GuiGraphicsExtractor graphics, float x, float y, float size, float radius) {
        PlayerHead.of(x, y, size).radius(radius).render(graphics);
    }

    public static void drawCircleHead(GuiGraphicsExtractor graphics, float x, float y, float size) {
        PlayerHead.of(x, y, size).circle().render(graphics);
    }

    public static void drawRoundedHead(GuiGraphicsExtractor graphics, GameProfile profile, float x, float y, float size, float radius) {
        PlayerHead.of(x, y, size).profile(profile).radius(radius).render(graphics);
    }

    public static void drawRoundedHead(GuiGraphicsExtractor graphics, AbstractClientPlayer player, float x, float y, float size, float radius) {
        PlayerHead.of(x, y, size).player(player).radius(radius).render(graphics);
    }

    public static void drawRoundedHead(GuiGraphicsExtractor graphics, PlayerInfo info, float x, float y, float size, float radius) {
        PlayerHead.of(x, y, size).info(info).radius(radius).render(graphics);
    }
}
