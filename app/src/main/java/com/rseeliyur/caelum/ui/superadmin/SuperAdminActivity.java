package com.rseeliyur.caelum.ui.superadmin;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GravityCompat;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.AppBarConfiguration;
import androidx.navigation.ui.NavigationUI;

import com.google.firebase.auth.FirebaseAuth;
import com.rseeliyur.caelum.R;
import com.rseeliyur.caelum.databinding.ActivitySuperAdminBinding;
import com.rseeliyur.caelum.ui.auth.LoginActivity;
import com.rseeliyur.caelum.util.NavTransitionAnimator;
import com.rseeliyur.caelum.util.AppUpdateManager;
import com.rseeliyur.caelum.util.SessionManager;

public class SuperAdminActivity extends AppCompatActivity {

    private ActivitySuperAdminBinding binding;
    private AppBarConfiguration appBarConfiguration;
    private NavController navController;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySuperAdminBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        AppUpdateManager.promptIfAvailable(this);

        setSupportActionBar(binding.toolbar);

        NavHostFragment navHostFragment = (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.nav_host_fragment_super_admin);

        if (navHostFragment != null) {
            navController = navHostFragment.getNavController();
            NavTransitionAnimator.attach(navController, navHostFragment);

            appBarConfiguration = new AppBarConfiguration.Builder(
                    R.id.superAdminDashboardFragment, R.id.orgListFragment, R.id.appControlFragment)
                    .setOpenableLayout(binding.drawerLayout)
                    .build();

            NavigationUI.setupActionBarWithNavController(this, navController, appBarConfiguration);
            binding.navView.setNavigationItemSelectedListener(item -> {
                if (item.getItemId() == R.id.action_sign_out) {
                    FirebaseAuth.getInstance().signOut();
                    SessionManager.getInstance().logout();
                    Intent intent = new Intent(this, LoginActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    finish();
                    return true;
                }
                boolean handled = NavigationUI.onNavDestinationSelected(item, navController);
                if (handled) binding.drawerLayout.closeDrawer(GravityCompat.START);
                return handled;
            });
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        if (navController != null) {
            return NavigationUI.navigateUp(navController, appBarConfiguration)
                    || super.onSupportNavigateUp();
        }
        return super.onSupportNavigateUp();
    }
}
