package com.ion.redux.client.modules.settings;

import com.ion.redux.client.core.config.ConfigManager;
import java.util.function.BooleanSupplier;

public abstract class Setting<T> {
    private final String name;
    private final T defaultValue;
    private T value;
    private BooleanSupplier visibility = () -> true;

    protected Setting(String name, T defaultValue) {
        this.name = name;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
    }

    public String name() {
        return name;
    }

    public T defaultValue() {
        return defaultValue;
    }

    public T get() {
        return value;
    }

    public void set(T value) {
        this.value = value;
        ConfigManager.markDirty();
    }

    public void reset() {
        set(defaultValue);
    }

    public boolean isVisible() {
        return visibility.getAsBoolean();
    }

    @SuppressWarnings("unchecked")
    public <S extends Setting<T>> S visible(BooleanSupplier visibility) {
        this.visibility = visibility != null ? visibility : () -> true;
        return (S) this;
    }
}
