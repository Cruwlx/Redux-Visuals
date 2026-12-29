package com.ion.redux.client.render.weather;

public enum WeatherMode {
    NONE(0, "Ванильная"),
    WINTER(1, "Зима");

    private final int id;
    private final String displayName;

    WeatherMode(int id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    public int id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public boolean isActive() {
        return this != NONE;
    }

    public static WeatherMode fromSettingName(String name) {
        if ("Зима".equals(name)) {
            return WINTER;
        }
        return NONE;
    }
}
