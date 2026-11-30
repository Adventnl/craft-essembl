package com.fittingroom.android;

import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

final class SwipeAction implements View.OnTouchListener {
    private final View card;
    private final Runnable right, left;
    private final int slop;
    private float startX, startY;
    private boolean horizontal;

    SwipeAction(View card, Runnable right, Runnable left) {
        this.card = card;
        this.right = right;
        this.left = left;
        slop = ViewConfiguration.get(card.getContext()).getScaledTouchSlop();
    }

    @Override public boolean onTouch(View view, MotionEvent event) {
        float x = event.getRawX(), y = event.getRawY();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                card.animate().cancel();
                startX = x;
                startY = y;
                horizontal = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = x - startX;
                if (!horizontal && Math.abs(dx) > slop && Math.abs(dx) > 1.35f * Math.abs(y - startY)) {
                    horizontal = true;
                    card.getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (horizontal && Motion.enabled()) {
                    card.setTranslationX(dx * .65f);
                    card.setRotation(dx * .035f);
                }
                return true;
            case MotionEvent.ACTION_UP:
                float distance = x - startX;
                settle();
                if (horizontal && Math.abs(distance) > Math.max(slop * 3f, card.getWidth() * .16f)) {
                    if (distance > 0) right.run(); else left.run();
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                settle();
                return true;
            default:
                return true;
        }
    }

    private void settle() {
        if (Motion.enabled()) card.animate().translationX(0).rotation(0).setDuration(340).setInterpolator(Motion.SETTLE).start();
    }
}
