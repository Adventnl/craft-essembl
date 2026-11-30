package com.fittingroom.android;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.StateListAnimator;
import android.animation.ValueAnimator;
import android.view.View;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

final class Motion {
    static final Interpolator CURRENT = new PathInterpolator(.18f, .77f, .23f, 1f);
    static final Interpolator ENTER = new PathInterpolator(.14f, .88f, .22f, 1f);
    static final Interpolator EXIT = new PathInterpolator(.46f, .02f, .86f, .41f);
    static final Interpolator SETTLE = value ->
        value == 1f ? 1f : (float) (1 - Math.exp(-7.2 * value) * Math.cos(8.0 * value));

    private Motion() {}

    static boolean enabled() { return ValueAnimator.areAnimatorsEnabled(); }

    static void press(View view) {
        StateListAnimator states = new StateListAnimator();
        states.addState(new int[]{android.R.attr.state_pressed, android.R.attr.state_enabled}, scale(.955f, 110, CURRENT));
        states.addState(new int[]{}, scale(1f, 290, SETTLE));
        view.setStateListAnimator(states);
    }

    private static AnimatorSet scale(float value, long duration, Interpolator ease) {
        AnimatorSet set = new AnimatorSet();
        set.playTogether(ObjectAnimator.ofFloat((Object) null, "scaleX", value), ObjectAnimator.ofFloat((Object) null, "scaleY", value));
        set.setDuration(duration);
        set.setInterpolator(ease);
        return set;
    }

    static void enter(View view, float x, float y, float scale, long duration, long delay) {
        if (!enabled()) return;
        view.setAlpha(0);
        view.setTranslationX(x);
        view.setTranslationY(y);
        view.setScaleX(scale);
        view.setScaleY(scale);
        view.animate().alpha(1).translationX(0).translationY(0).scaleX(1).scaleY(1)
            .setInterpolator(ENTER).setDuration(duration).setStartDelay(delay).start();
    }

    static void reject(View view, float distance) {
        if (!enabled()) return;
        ObjectAnimator shake = ObjectAnimator.ofFloat(view, View.TRANSLATION_X, 0, -distance, distance, -distance/2, 0);
        shake.setInterpolator(CURRENT);
        shake.setDuration(340);
        shake.start();
    }

    static void pop(View view) {
        if (!enabled()) return;
        view.animate().cancel();
        view.setScaleX(.78f);
        view.setScaleY(.78f);
        view.animate().scaleX(1).scaleY(1).setDuration(360).setStartDelay(0).setInterpolator(SETTLE).start();
    }
}
