package com.rseeliyur.caelum.model;

import com.google.firebase.database.IgnoreExtraProperties;

@IgnoreExtraProperties
public class User {
    public String uid;
    public String name;
    public String email;
    public String photoUrl;
    public String orgId;
    public String roleId;
    public String branchId; // null = all branches for Org Admin
    public boolean active;

    // One-time pass / QR shift authentication fields
    public String authSecret;
    public boolean shiftOnly;
    public int shiftDurationHours = 8;
    public long lastOtpIssuedAt;

    public User() {}

    public User(String uid, String name, String email, String photoUrl, String orgId, String roleId, String branchId, boolean active) {
        this.uid = uid;
        this.name = name;
        this.email = email;
        this.photoUrl = photoUrl;
        this.orgId = orgId;
        this.roleId = roleId;
        this.branchId = branchId;
        this.active = active;
    }
}
