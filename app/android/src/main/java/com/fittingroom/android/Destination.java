package com.fittingroom.android;

enum Destination {
    TODAY("Today", "today"),
    WARDROBE("Wardrobe", "hanger"),
    STUDIO("Studio", "studio"),
    CATALOG("Catalog", "grid");

    final String label;
    final String icon;

    Destination(String label, String icon) {
        this.label = label;
        this.icon = icon;
    }

    static Destination restore(int index) {
        Destination[] destinations = values();
        return index >= 0 && index < destinations.length ? destinations[index] : TODAY;
    }
}
