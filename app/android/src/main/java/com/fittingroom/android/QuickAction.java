package com.fittingroom.android;

import java.util.function.Consumer;

enum QuickAction {
    ADD_CLOTHES("Add clothes", "camera", app -> app.photoFlow.choose(PhotoFlow.Mode.CLOSET)),
    FROM_PHOTO("Make an outfit from a photo", "studio", app -> app.photoFlow.choose(PhotoFlow.Mode.OUTFIT)),
    CHECK_OUTFIT("Check my outfit", "photo", app -> app.photoFlow.choose(PhotoFlow.Mode.CHECK)),
    OUTFIT_IDEAS("Get outfit ideas", "spark", app -> app.studio.openIdeas(""));

    final String label;
    final String icon;
    final Consumer<MainActivity> run;

    QuickAction(String label, String icon, Consumer<MainActivity> run) {
        this.label = label;
        this.icon = icon;
        this.run = run;
    }
}
