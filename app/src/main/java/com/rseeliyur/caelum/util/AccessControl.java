package com.rseeliyur.caelum.util;

import androidx.fragment.app.Fragment;
import androidx.navigation.NavController;
import androidx.navigation.Navigation;

import android.widget.Toast;

import com.rseeliyur.caelum.R;

public final class AccessControl {
    private AccessControl() {}

    public static boolean canAccess(int destinationId, SessionManager session) {
        if (destinationId == R.id.dashboardFragment) return true;
        if (destinationId == R.id.notificationsFragment) {
            return session.canManageInventory() || session.canManagePurchase()
                    || session.canManageSales() || session.canManageMasters();
        }
        if (destinationId == R.id.itemsFragment || destinationId == R.id.itemEditorFragment) return session.canManageMasters();
        if (destinationId == R.id.purchaseFragment) return session.canManagePurchase();
        if (destinationId == R.id.salesFragment) return session.canManageSales();
        if (destinationId == R.id.adjustmentFragment) return session.canManageInventory();
        if (destinationId == R.id.reportsFragment) return session.isAdmin() || session.canManageFinance();
        if (destinationId == R.id.financeFragment) return session.canManageFinance();
        if (destinationId == R.id.orgProfileFragment || destinationId == R.id.branchManagerFragment
                || destinationId == R.id.logListFragment) return session.isAdmin();
        if (destinationId == R.id.usersRolesFragment || destinationId == R.id.roleEditorFragment
                || destinationId == R.id.userEditorFragment) return session.canManageUsers();
        return false;
    }

    public static boolean redirectIfDenied(Fragment fragment, int destinationId) {
        if (canAccess(destinationId, SessionManager.getInstance())) return false;

        Toast.makeText(fragment.requireContext(), R.string.access_denied, Toast.LENGTH_SHORT).show();
        NavController controller = Navigation.findNavController(fragment.requireView());
        if (!controller.popBackStack(R.id.dashboardFragment, false)) {
            controller.navigate(R.id.dashboardFragment);
        }
        return true;
    }
}
