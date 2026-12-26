package com.rseeliyur.caelum.util;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.rseeliyur.caelum.R;
import com.rseeliyur.caelum.model.Role;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class AccessControlTest {
    private final SessionManager session = SessionManager.getInstance();

    @Before
    public void setUp() {
        session.logout();
    }

    @After
    public void tearDown() {
        session.logout();
    }

    @Test
    public void salesPermissionDoesNotGrantPurchaseOrFinanceAccess() {
        Role salesRole = new Role("sales", "Sales", "Sales access");
        salesRole.canManageSales = true;
        session.setCurrentRole(salesRole);

        assertTrue(AccessControl.canAccess(R.id.salesFragment, session));
        assertFalse(AccessControl.canAccess(R.id.purchaseFragment, session));
        assertFalse(AccessControl.canAccess(R.id.financeFragment, session));
        assertFalse(AccessControl.canAccess(R.id.usersRolesFragment, session));
    }

    @Test
    public void adminCanAccessProtectedDestinations() {
        session.setCurrentRole(new Role("admin", "Administrator", "Full access"));

        assertTrue(AccessControl.canAccess(R.id.salesFragment, session));
        assertTrue(AccessControl.canAccess(R.id.purchaseFragment, session));
        assertTrue(AccessControl.canAccess(R.id.financeFragment, session));
        assertTrue(AccessControl.canAccess(R.id.logListFragment, session));
    }
}
