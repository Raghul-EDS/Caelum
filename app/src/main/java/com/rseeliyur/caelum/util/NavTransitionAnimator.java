package com.rseeliyur.caelum.util;

import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.fragment.app.Fragment;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.fragment.NavHostFragment;

public final class NavTransitionAnimator {
    private NavTransitionAnimator() {}

    public static void attach(NavController controller, NavHostFragment navHost) {
        controller.addOnDestinationChangedListener((NavController ignored, NavDestination destination, android.os.Bundle args) -> {
            View hostView = navHost.getView();
            if (hostView == null) return;
            hostView.post(() -> {
                Fragment fragment = navHost.getChildFragmentManager().getPrimaryNavigationFragment();
                View page = fragment != null ? fragment.getView() : null;
                if (page == null) return;

                page.animate().cancel();
                page.setAlpha(0f);
                page.setTranslationY(8f * page.getResources().getDisplayMetrics().density);
                page.animate()
                        .alpha(1f)
                        .translationY(0f)
                        .setDuration(200)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
            });
        });
    }
}
