package com.rseeliyur.caelum.model;

import com.google.firebase.database.IgnoreExtraProperties;

@IgnoreExtraProperties
public class Role {
    public String id;
    public String name;
    public String description;
    
    // Permissions
    public boolean canManageMasters;
    public boolean canManagePurchase;
    public boolean canManageSales;
    public boolean canManageFinance;
    public boolean canManageInventory;
    public boolean canManageUsers;
    public boolean canPost;
    public boolean canVoid;
    public boolean canPrint;

    public Role() {}

    public Role(String id, String name, String description) {
        this.id = id;
        this.name = name;
        this.description = description;
    }
}
