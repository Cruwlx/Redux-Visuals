package com.ion.redux.client.modules;

public enum Category {
    COMBAT("Combat"),
    PLAYER("Player"),
    WORLD("World"),
    INTERFACE("Interface"),
    MISC("Misc");

    private final String title;

    Category(String title) {
        this.title = title;
    }

    public String title() {
        return title;
    }
}
