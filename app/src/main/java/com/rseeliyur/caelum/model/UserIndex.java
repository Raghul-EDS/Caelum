package com.rseeliyur.caelum.model;

import com.google.firebase.database.IgnoreExtraProperties;

@IgnoreExtraProperties
public class UserIndex {
    public String orgId;
    public String branchId;
    public String roleType; // SUPER_ADMIN | ORG_ADMIN | BRANCH_USER

    public UserIndex() {}

    public UserIndex(String orgId, String branchId, String roleType) {
        this.orgId = orgId;
        this.branchId = branchId;
        this.roleType = roleType;
    }
}
