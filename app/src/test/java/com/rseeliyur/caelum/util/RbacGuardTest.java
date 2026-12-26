package com.rseeliyur.caelum.util;

import static org.junit.Assert.*;

import com.rseeliyur.caelum.model.Role;
import com.rseeliyur.caelum.model.User;
import com.rseeliyur.caelum.model.UserIndex;

import org.junit.Before;
import org.junit.Test;

public class RbacGuardTest {

    private SessionManager sessionManager;

    @Before
    public void setUp() {
        sessionManager = SessionManager.getInstance();
        sessionManager.logout();
    }

    @Test
    public void testAdminFullAccess() {
        Role adminRole = new Role("admin", "Admin", "Full Access");
        sessionManager.setCurrentRole(adminRole);
        
        assertTrue(sessionManager.isAdmin());
        assertTrue(sessionManager.canManageMasters());
        assertTrue(sessionManager.canManagePurchase());
        assertTrue(sessionManager.canManageSales());
        assertTrue(sessionManager.canPost());
        assertTrue(sessionManager.canVoid());
    }

    @Test
    public void testBranchUserRestricted() {
        Role salesRole = new Role("sales_only", "Sales Only", "Only Sales");
        salesRole.canManageSales = true;
        salesRole.canPrint = true;
        // All others false by default
        
        sessionManager.setCurrentRole(salesRole);
        
        assertFalse(sessionManager.isAdmin());
        assertFalse(sessionManager.canManageMasters());
        assertFalse(sessionManager.canManagePurchase());
        assertTrue(sessionManager.canManageSales());
        assertFalse(sessionManager.canPost());
        assertTrue(sessionManager.canPrint());
    }

    @Test
    public void testOrgAdminAccess() {
        // Typically Org Admin would have 'admin' roleId
        Role adminRole = new Role("admin", "Org Admin", "Full Org Access");
        sessionManager.setCurrentRole(adminRole);
        
        assertTrue(sessionManager.canManageUsers());
        assertTrue(sessionManager.canManageFinance());
    }
}
