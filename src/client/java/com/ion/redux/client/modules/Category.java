package com.ion.redux.client.modules;

public enum Category {
    EFFECTS("Effects"),
    DISPLAY("Display"),
    OTHER("Other");

    private final String title;

    Category(String title) {
        this.title = title;
    }

    public String title() {
        return title;
    }
}
