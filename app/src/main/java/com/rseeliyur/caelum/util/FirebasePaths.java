package com.rseeliyur.caelum.util;

public class FirebasePaths {
    // Platform Level
    public static final String PLATFORM_CONFIG = "platform/config";
    public static final String SUPER_ADMINS = "platform/super_admins";
    public static final String PLATFORM_LOGS = "platform/logs";
    
    // User Index for fast routing
    public static final String USER_INDEX = "user_index";

    // Organization Level (requires orgId)
    public static String getOrgPath(String orgId) {
        return "orgs/" + orgId;
    }

    public static String getUsersPath(String orgId) {
        return getOrgPath(orgId) + "/users";
    }

    public static String getRemovedUsersPath(String orgId) {
        return getOrgPath(orgId) + "/removed_users";
    }

    public static String getBranchesPath(String orgId) {
        return getOrgPath(orgId) + "/branches";
    }

    public static String getRolesPath(String orgId) {
        return getOrgPath(orgId) + "/roles";
    }

    public static String getItemsPath(String orgId) {
        return getOrgPath(orgId) + "/items";
    }

    public static String getStockPath(String orgId, String branchId) {
        return getOrgPath(orgId) + "/stock/" + branchId;
    }

    public static String getPurchasesPath(String orgId, String branchId) {
        return getOrgPath(orgId) + "/documents/" + branchId + "/purchases";
    }

    public static String getSalesPath(String orgId, String branchId) {
        return getOrgPath(orgId) + "/documents/" + branchId + "/sales";
    }

    public static String getPostingsPath(String orgId) {
        return getOrgPath(orgId) + "/postings";
    }

    public static String getJournalsPath(String orgId, String branchId) {
        return getOrgPath(orgId) + "/ledger/" + branchId + "/journals";
    }

    public static String getStockMovementsPath(String orgId, String branchId) {
        return getOrgPath(orgId) + "/ledger/" + branchId + "/stock_movements";
    }

    public static String getAlertsPath(String orgId, String uid) {
        return getOrgPath(orgId) + "/alerts/" + uid;
    }

    public static String getLoginPassesPath(String orgId) {
        return getOrgPath(orgId) + "/login_passes";
    }

    public static String getOrgLogsPath(String orgId) {
        return getOrgPath(orgId) + "/logs";
    }
}
