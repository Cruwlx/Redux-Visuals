package com.ion.redux.client.modules;

import com.ion.redux.client.ReduxClient;
import com.ion.redux.client.core.config.ConfigManager;
import com.ion.redux.client.modules.settings.Setting;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public abstract class Module {
    private final String name;
    private final String description;
    private final Category category;
    private final List<Setting<?>> settings = new ArrayList<>();
    private boolean enabled;
    private boolean blockedByServer;
    private boolean holdBind;
    private int keyCode = InputConstants.UNKNOWN.getValue();

    protected Module(String name, String description, Category category) {
        this.name = name;
        this.description = description;
        this.category = category;
    }

    public String name() {
        return name;
    }

    public String description() {
        return description;
    }

    public Category category() {
        return category;
    }

    protected <S extends Setting<?>> S addSetting(S setting) {
        settings.add(setting);
        return setting;
    }

    public List<Setting<?>> settings() {
        return Collections.unmodifiableList(settings);
    }

    public boolean hasSettings() {
        return !settings.isEmpty();
    }

    public boolean isEnabled() {
        return enabled && !blockedByServer;
    }

    public boolean isConfigEnabled() {
        return enabled;
    }

    public boolean isBlockedByServer() {
        return blockedByServer;
    }

    public void setBlockedByServer(boolean blocked) {
        if (this.blockedByServer == blocked) {
            return;
        }
        this.blockedByServer = blocked;
        if (this.enabled) {
            if (blocked) {
                if (ReduxClient.getEventBus() != null) {
                    ReduxClient.getEventBus().unregister(this);
                }
                onDisable();
            } else {
                if (ReduxClient.getEventBus() != null) {
                    ReduxClient.getEventBus().register(this);
                }
                onEnable();
            }
        }
    }

    public boolean holdBind() {
        return holdBind;
    }

    public void setHoldBind(boolean hold) {
        if (holdBind != hold) {
            holdBind = hold;
            ConfigManager.markDirty();
        }
    }

    public int keyCode() {
        return keyCode;
    }

    public void setKeyCode(int keyCode) {
        if (this.keyCode != keyCode) {
            this.keyCode = keyCode;
            ConfigManager.markDirty();
        }
    }

    public void toggle() {
        if (blockedByServer) {
            return;
        }
        setEnabled(!enabled);
    }

    public void setEnabled(boolean enabled) {
        if (this.blockedByServer) {
            return;
        }
        if (this.enabled == enabled) {
            return;
        }
        this.enabled = enabled;
        if (enabled) {
            if (ReduxClient.getEventBus() != null) {
                ReduxClient.getEventBus().register(this);
            }
            onEnable();
        } else {
            if (ReduxClient.getEventBus() != null) {
                ReduxClient.getEventBus().unregister(this);
            }
            onDisable();
        }
        ConfigManager.markDirty();
    }

    protected void onEnable() {
    }

    protected void onDisable() {
    }
}
