package com.rseeliyur.caelum.model;

import com.google.firebase.database.IgnoreExtraProperties;
import java.util.Map;

@IgnoreExtraProperties
public class Organization {
    public String orgId;
    public Meta meta;
    public Map<String, Branch> branches;
    public Map<String, Role> roles;

    public Organization() {}

    public static class Meta {
        public String name;
        public String legalName;
        public String logoUrl;
        public String taxId;
        public String currency;
        public String address;
        public String phone;
        public String email;
        public String status; // ACTIVE | SUSPENDED | TRIAL_EXPIRED
        public String plan;
        public Long createdAt;

        public Meta() {}
    }

    public static class Branch {
        public String branchId;
        public String name;
        public String code;
        public String address;
        public String phone;
        public String managerUid;
        public boolean active;

        public Branch() {}
    }

    public static class Role {
        public String roleId;
        public String name;
        public Rights rights;

        public Role() {}

        public static class Rights {
            public boolean masters;
            public boolean purchase;
            public boolean sales;
            public boolean stock;
            public boolean finance;
            public boolean print;
            public boolean approve;
            public boolean reports;
            public boolean branchSwitch;

            public Rights() {}
        }
    }
}
