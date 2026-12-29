package com.ion.redux.client.modules.settings;

public final class TextSetting extends Setting<String> {
    public TextSetting(String name, String initial) {
        super(name, initial);
    }

    @Override
    public void set(String value) {
        if (!get().equals(value)) super.set(value);
    }
}
