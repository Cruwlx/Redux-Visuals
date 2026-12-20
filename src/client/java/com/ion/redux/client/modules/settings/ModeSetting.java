package com.ion.redux.client.modules.settings;

import java.util.List;

public final class ModeSetting extends Setting<String> {
    private final List<String> modes;

    public ModeSetting(String name, String defaultValue, List<String> modes) {
        super(name, defaultValue);
        if (modes == null || modes.isEmpty()) {
            throw new IllegalArgumentException("Modes list must not be empty");
        }
        this.modes = List.copyOf(modes);
        set(defaultValue);
    }

    public List<String> modes() {
        return modes;
    }

    public boolean is(String mode) {
        return get().equalsIgnoreCase(mode);
    }

    public void cycle(int step) {
        int index = modes.indexOf(get());
        if (index < 0) {
            index = 0;
        }
        int next = Math.floorMod(index + step, modes.size());
        set(modes.get(next));
    }

    @Override
    public void set(String value) {
        if (value == null) {
            return;
        }
        for (int i = 0; i < modes.size(); i++) {
            String candidate = modes.get(i);
            if (candidate.equalsIgnoreCase(value)) {
                super.set(candidate);
                return;
            }
        }
    }
}
