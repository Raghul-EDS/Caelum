package com.rseeliyur.caelum;

import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GravityCompat;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.AppBarConfiguration;
import androidx.navigation.ui.NavigationUI;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.rseeliyur.caelum.databinding.ActivityMainBinding;
import com.rseeliyur.caelum.ui.auth.LoginActivity;
import com.rseeliyur.caelum.util.AccessControl;
import com.rseeliyur.caelum.util.AppUpdateManager;
import com.rseeliyur.caelum.util.Logger;
import com.rseeliyur.caelum.util.NavTransitionAnimator;
import com.rseeliyur.caelum.util.SessionManager;

public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;
    private AppBarConfiguration appBarConfiguration;
    private NavController navController;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.toolbar);

        NavHostFragment navHostFragment = (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.nav_host_fragment);

        if (navHostFragment != null) {
            navController = navHostFragment.getNavController();
            NavTransitionAnimator.attach(navController, navHostFragment);

            appBarConfiguration = new AppBarConfiguration.Builder(
                    R.id.dashboardFragment,
                    R.id.itemsFragment,
                    R.id.purchaseFragment,
                    R.id.salesFragment,
                    R.id.reportsFragment)
                    .setOpenableLayout(binding.drawerLayout)
                    .build();

            NavigationUI.setupActionBarWithNavController(this, navController, appBarConfiguration);
            NavigationUI.setupWithNavController(binding.bottomNav, navController);

            binding.navView.setNavigationItemSelectedListener(item -> {
                int id = item.getItemId();
                if (id == R.id.action_sign_out) {
                    signOut();
                    return true;
                } else if (id == R.id.action_report_bug) {
                    showBugReportDialog();
                    binding.drawerLayout.closeDrawer(GravityCompat.START);
                    return true;
                }
                if (!AccessControl.canAccess(id, SessionManager.getInstance())) {
                    Toast.makeText(this, R.string.access_denied, Toast.LENGTH_SHORT).show();
                    binding.drawerLayout.closeDrawer(GravityCompat.START);
                    return true;
                }
                boolean handled = NavigationUI.onNavDestinationSelected(item, navController);
                if (handled) {
                    binding.drawerLayout.closeDrawer(GravityCompat.START);
                }
                return handled;
            });

            // Hide bottom navigation on deep editor screens for clean focus
            navController.addOnDestinationChangedListener((controller, destination, arguments) -> {
                int id = destination.getId();
                boolean isTopLevel = id == R.id.dashboardFragment
                        || id == R.id.itemsFragment
                        || id == R.id.purchaseFragment
                        || id == R.id.salesFragment
                        || id == R.id.reportsFragment;
                binding.bottomNav.setVisibility(isTopLevel ? View.VISIBLE : View.GONE);
                updateNavHeader();
            });
        }

        updateNavHeader();
        checkPermissions();
        AppUpdateManager.promptIfAvailable(this);
    }

    private void checkPermissions() {
        Menu menu = binding.navView.getMenu();
        Menu bottomMenu = binding.bottomNav.getMenu();
        SessionManager sm = SessionManager.getInstance();
        
        // Operations
        boolean canManageMasters = sm.canManageMasters();
        boolean canManagePurchase = sm.canManagePurchase();
        boolean canManageSales = sm.canManageSales();
        menu.findItem(R.id.itemsFragment).setVisible(canManageMasters);
        menu.findItem(R.id.purchaseFragment).setVisible(canManagePurchase);
        menu.findItem(R.id.salesFragment).setVisible(canManageSales);
        menu.findItem(R.id.adjustmentFragment).setVisible(sm.canManageInventory());
        bottomMenu.findItem(R.id.itemsFragment).setVisible(canManageMasters);
        bottomMenu.findItem(R.id.purchaseFragment).setVisible(canManagePurchase);
        bottomMenu.findItem(R.id.salesFragment).setVisible(canManageSales);
        
        // Insights
        menu.findItem(R.id.reportsFragment).setVisible(sm.isAdmin() || sm.canManageFinance());
        menu.findItem(R.id.financeFragment).setVisible(sm.canManageFinance());
        menu.findItem(R.id.notificationsFragment).setVisible(sm.canManageInventory()
                || sm.canManagePurchase() || sm.canManageSales() || sm.canManageMasters());
        bottomMenu.findItem(R.id.reportsFragment).setVisible(sm.isAdmin() || sm.canManageFinance());
        
        // Administration
        menu.findItem(R.id.orgProfileFragment).setVisible(sm.isAdmin());
        menu.findItem(R.id.branchManagerFragment).setVisible(sm.isAdmin());
        menu.findItem(R.id.usersRolesFragment).setVisible(sm.canManageUsers());
        menu.findItem(R.id.logListFragment).setVisible(sm.isAdmin());
    }

    private void showBugReportDialog() {
        TextInputEditText input = new TextInputEditText(this);
        input.setHint("Describe the problem or case...");
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad, pad, pad);
        input.setMinLines(3);
        input.setGravity(android.view.Gravity.TOP);

        new MaterialAlertDialogBuilder(this)
                .setTitle("Report a Problem")
                .setMessage("Your report will be sent to the system administrator for debugging.")
                .setView(input)
                .setPositiveButton("Send Report", (d, w) -> {
                    String msg = input.getText() != null ? input.getText().toString().trim() : "";
                    if (msg.isEmpty()) {
                        Toast.makeText(this, "Please describe the problem before sending.",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Toast.makeText(this, "Saving report…", Toast.LENGTH_SHORT).show();
                    Logger.reportCase("UserReport", msg, result -> {
                        if (isFinishing() || isDestroyed()) return;
                        String status;
                        switch (result) {
                            case SAVED_LOCALLY:
                                status = "Report saved on this device. Sending to the admin database…";
                                break;
                            case SENT_TO_DATABASE:
                                status = "Report sent to the admin database.";
                                break;
                            case QUEUED_FOR_RETRY:
                                status = "Report is saved on this device but not synced. Open Logs or retry when online.";
                                break;
                            default:
                                status = "Report could not be saved. Please try again.";
                                break;
                        }
                        Toast.makeText(this, status, Toast.LENGTH_LONG).show();
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void updateNavHeader() {
        if (binding.navView.getHeaderCount() == 0) return;
        View header = binding.navView.getHeaderView(0);
        TextView tvOrg = header.findViewById(R.id.tv_nav_org_name);
        TextView tvUser = header.findViewById(R.id.textViewUserEmail);
        TextView tvRole = header.findViewById(R.id.tv_nav_role_badge);

        SessionManager sm = SessionManager.getInstance();
        FirebaseUser fbUser = FirebaseAuth.getInstance().getCurrentUser();

        if (tvOrg != null) tvOrg.setText(sm.getOrgName());
        if (tvUser != null) {
            String email = sm.getCurrentUser() != null && sm.getCurrentUser().email != null
                    ? sm.getCurrentUser().email
                    : (fbUser != null && fbUser.getEmail() != null ? fbUser.getEmail() : "team@caelum.app");
            tvUser.setText(email);
        }
        if (tvRole != null) {
            String role = sm.getCurrentRole() != null && sm.getCurrentRole().name != null
                    ? sm.getCurrentRole().name : "Member";
            String shiftLeft = com.rseeliyur.caelum.util.ShiftSessionStore.remainingShiftLabel(this);
            String label = role + " · " + sm.getSelectedBranchName();
            if (shiftLeft != null) label += " · " + shiftLeft;
            tvRole.setText(label);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (com.rseeliyur.caelum.util.ShiftSessionStore.isShiftExpired(this)) {
            FirebaseAuth.getInstance().signOut();
            com.rseeliyur.caelum.util.ShiftSessionStore.clear(this);
            SessionManager.getInstance().logout();
            Intent intent = new Intent(this, LoginActivity.class);
            intent.putExtra("expired_message", "Your shift session has ended. Scan your admin's QR code or request a new 60s One-Time Pass.");
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        }
        checkPermissions();
    }

    private void signOut() {
        FirebaseAuth.getInstance().signOut();
        com.rseeliyur.caelum.util.ShiftSessionStore.clear(this);
        SessionManager.getInstance().logout();
        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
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
