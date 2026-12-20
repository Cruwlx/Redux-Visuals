package com.ion.redux.client.modules.settings;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class MultiModeSetting extends Setting<Set<String>> {
    private final List<String> modes;
    private final Set<String> defaultValues;

    public MultiModeSetting(String name, List<String> modes, Collection<String> defaults) {
        super(name, new LinkedHashSet<>());
        if (modes == null || modes.isEmpty()) {
            throw new IllegalArgumentException("Modes list must not be empty");
        }
        this.modes = List.copyOf(modes);
        setValues(defaults);
        this.defaultValues = get();
    }

    @Override
    public void reset() {
        setValues(defaultValues);
    }

    public List<String> modes() {
        return modes;
    }

    public boolean isEnabled(String mode) {
        for (String active : get()) {
            if (active.equalsIgnoreCase(mode)) {
                return true;
            }
        }
        return false;
    }

    public void setEnabled(String mode, boolean enabled) {
        String matched = matchMode(mode);
        if (matched == null) {
            return;
        }
        LinkedHashSet<String> next = new LinkedHashSet<>(get());
        if (enabled) {
            next.add(matched);
        } else {
            next.remove(matched);
        }
        super.set(Collections.unmodifiableSet(next));
    }

    public void toggle(String mode) {
        setEnabled(mode, !isEnabled(mode));
    }

    public void setValues(Collection<String> values) {
        LinkedHashSet<String> next = new LinkedHashSet<>();
        if (values != null) {
            for (String v : values) {
                String matched = matchMode(v);
                if (matched != null) {
                    next.add(matched);
                }
            }
        }
        super.set(Collections.unmodifiableSet(next));
    }

    @Override
    public void set(Set<String> value) {
        setValues(value);
    }

    public String summary() {
        int count = get().size();
        if (count == 0) {
            return "Нет";
        }
        if (count == modes.size()) {
            return "Все";
        }
        if (count == 1) {
            return get().iterator().next();
        }
        return count + " / " + modes.size();
    }

    private String matchMode(String raw) {
        if (raw == null) {
            return null;
        }
        for (int i = 0; i < modes.size(); i++) {
            String candidate = modes.get(i);
            if (candidate.equalsIgnoreCase(raw)) {
                return candidate;
            }
        }
        return null;
    }
}
