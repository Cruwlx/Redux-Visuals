package com.ion.redux.client.modules.settings;

public final class SliderSetting extends Setting<Float> {
    private final float min;
    private final float max;
    private final float step;
    private final String suffix;
    private boolean showActualValue;

    public SliderSetting(String name, float defaultValue, float min, float max, float step) {
        this(name, defaultValue, min, max, step, "");
    }

    public SliderSetting(String name, float defaultValue, float min, float max, float step, String suffix) {
        super(name, defaultValue);
        this.min = min;
        this.max = Math.max(min + 1.0E-4F, max);
        this.step = Math.max(0.0F, step);
        this.suffix = suffix == null ? "" : suffix;
        set(defaultValue);
    }

    public float min() {
        return min;
    }

    public float max() {
        return max;
    }

    public float step() {
        return step;
    }

    public String suffix() {
        return suffix;
    }

    public float floatValue() {
        return get();
    }

    public float normalized() {
        return Math.clamp((get() - min) / (max - min), 0.0F, 1.0F);
    }

    public void setNormalized(float progress) {
        float t = Math.clamp(progress, 0.0F, 1.0F);
        set(min + t * (max - min));
    }

    @Override
    public void set(Float value) {
        float clamped = Math.clamp(value, min, max);
        if (step > 0.0F) {
            float steps = Math.round((clamped - min) / step);
            clamped = Math.clamp(min + steps * step, min, max);
        }
        super.set(clamped);
    }

    public SliderSetting showActualValue() {
        showActualValue = true;
        return this;
    }

    public String formattedValue() {
        if (showActualValue) {
            return Math.round(floatValue()) + suffix;
        }
        int percent = Math.round(1.0F + normalized() * 99.0F);
        return Math.clamp(percent, 1, 100) + "%";
    }
}
