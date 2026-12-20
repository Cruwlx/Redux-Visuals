package com.ion.redux.client.modules.settings;

public final class BooleanSetting extends Setting<Boolean> {
    public BooleanSetting(String name, boolean defaultValue) {
        super(name, defaultValue);
    }

    public boolean isEnabled() {
        return Boolean.TRUE.equals(get());
    }

    public void setEnabled(boolean enabled) {
        set(enabled);
    }

    public void toggle() {
        set(!isEnabled());
    }
}
