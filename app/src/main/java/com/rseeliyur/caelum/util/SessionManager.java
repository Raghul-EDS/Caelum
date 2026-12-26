package com.rseeliyur.caelum.util;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.rseeliyur.caelum.model.Role;
import com.rseeliyur.caelum.model.User;
import com.rseeliyur.caelum.model.UserIndex;

public class SessionManager {
    private static SessionManager instance;
    private User currentUser;
    private UserIndex userIndex;
    private Role currentRole;
    private String selectedBranchId;
    private String selectedBranchName;
    private String orgName;
    private String currencyCode = "USD";

    private final MutableLiveData<String> activeBranchLive = new MutableLiveData<>();
    private final MutableLiveData<String> currencySymbolLive = new MutableLiveData<>("$");

    private SessionManager() {}

    public static synchronized SessionManager getInstance() {
        if (instance == null) {
            instance = new SessionManager();
        }
        return instance;
    }

    public void setCurrentUser(User user) {
        this.currentUser = user;
        if (selectedBranchId == null && user != null && user.branchId != null) {
            setSelectedBranch(user.branchId, user.branchId);
        }
        Logger.syncPendingLogs();
    }

    public User getCurrentUser() {
        return currentUser;
    }

    public void setUserIndex(UserIndex index) {
        this.userIndex = index;
        if (selectedBranchId == null && index != null && index.branchId != null) {
            setSelectedBranch(index.branchId, index.branchId);
        }
        Logger.syncPendingLogs();
    }

    public UserIndex getUserIndex() {
        return userIndex;
    }

    public void setCurrentRole(Role role) {
        this.currentRole = role;
    }

    public Role getCurrentRole() {
        return currentRole;
    }

    public void setSelectedBranch(String branchId, String branchName) {
        this.selectedBranchId = branchId;
        this.selectedBranchName = branchName;
        safePost(this.activeBranchLive, branchId);
    }

    public String getSelectedBranchName() {
        if (selectedBranchName != null && !selectedBranchName.isEmpty()) return selectedBranchName;
        String id = getBranchId();
        return id != null ? id : "Main Branch";
    }

    public LiveData<String> getActiveBranchLive() {
        return activeBranchLive;
    }

    public void setOrgMeta(String name, String currency) {
        this.orgName = name;
        if (currency != null && !currency.trim().isEmpty()) {
            this.currencyCode = currency.trim().toUpperCase();
            safePost(this.currencySymbolLive, getCurrencySymbol());
        }
    }

    public String getOrgName() {
        return orgName != null && !orgName.isEmpty() ? orgName : "Caelum Workspace";
    }

    public String getCurrencyCode() {
        return currencyCode != null ? currencyCode : "USD";
    }

    public String getCurrencySymbol() {
        return FormatUtil.currencySymbolFor(currencyCode);
    }

    public LiveData<String> getCurrencySymbolLive() {
        return currencySymbolLive;
    }

    public String getOrgId() {
        return userIndex != null ? userIndex.orgId : (currentUser != null ? currentUser.orgId : null);
    }

    public String getBranchId() {
        if (selectedBranchId != null) return selectedBranchId;
        return userIndex != null ? userIndex.branchId : (currentUser != null ? currentUser.branchId : null);
    }

    public boolean canSwitchBranch() {
        return isAdmin() || (userIndex != null && userIndex.branchId == null) || (currentUser != null && currentUser.branchId == null);
    }

    public boolean isAdmin() {
        return currentRole != null && "admin".equals(currentRole.id);
    }

    public boolean canManageMasters() {
        return isAdmin() || (currentRole != null && currentRole.canManageMasters);
    }

    public boolean canManagePurchase() {
        return isAdmin() || (currentRole != null && currentRole.canManagePurchase);
    }

    public boolean canManageSales() {
        return isAdmin() || (currentRole != null && currentRole.canManageSales);
    }

    public boolean canManageFinance() {
        return isAdmin() || (currentRole != null && currentRole.canManageFinance);
    }

    public boolean canManageInventory() {
        return isAdmin() || (currentRole != null && currentRole.canManageInventory);
    }

    public boolean canManageUsers() {
        return isAdmin() || (currentRole != null && currentRole.canManageUsers);
    }

    public boolean canPost() {
        return isAdmin() || (currentRole != null && currentRole.canPost);
    }

    public boolean canVoid() {
        return isAdmin() || (currentRole != null && currentRole.canVoid);
    }

    public boolean canPrint() {
        return isAdmin() || (currentRole != null && currentRole.canPrint);
    }

    public void logout() {
        currentUser = null;
        userIndex = null;
        currentRole = null;
        selectedBranchId = null;
        selectedBranchName = null;
        orgName = null;
        currencyCode = "USD";
        safePost(activeBranchLive, null);
        safePost(currencySymbolLive, "$");
    }

    private static <T> void safePost(MutableLiveData<T> liveData, T value) {
        try {
            liveData.postValue(value);
        } catch (RuntimeException ignored) {
            // Occurs in plain JVM unit tests where Android Looper is not mocked.
        }
    }
}
