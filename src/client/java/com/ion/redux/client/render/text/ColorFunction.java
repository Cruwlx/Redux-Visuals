package com.ion.redux.client.render.text;

@FunctionalInterface
public interface ColorFunction {
    int color(int glyph, float x, float y);
}
