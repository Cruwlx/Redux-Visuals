package com.ion.redux.client.modules.settings;

public final class ActionSetting extends Setting<Runnable> {
    public ActionSetting(String name, Runnable action) {
        super(name, action);
    }
}
