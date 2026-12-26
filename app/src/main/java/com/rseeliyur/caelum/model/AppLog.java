package com.rseeliyur.caelum.model;

import com.google.firebase.database.IgnoreExtraProperties;

@IgnoreExtraProperties
public class AppLog {
    public String logId;
    public long timestamp;
    public String level; // INFO, WARN, ERROR, CRASH, CASE
    public String tag;
    public String message;
    public String stackTrace;
    public String userId;
    public String userName;
    public String deviceModel;
    public String deviceId;
    public String osVersion;
    public String appVersion;
    public String orgId;
    public String branchId;

    public AppLog() {}

    public AppLog(String logId, long timestamp, String level, String tag, String message, String stackTrace, 
                  String userId, String userName, String deviceModel, String deviceId, String osVersion, String appVersion,
                  String orgId, String branchId) {
        this.logId = logId;
        this.timestamp = timestamp;
        this.level = level;
        this.tag = tag;
        this.message = message;
        this.stackTrace = stackTrace;
        this.userId = userId;
        this.userName = userName;
        this.deviceModel = deviceModel;
        this.deviceId = deviceId;
        this.osVersion = osVersion;
        this.appVersion = appVersion;
        this.orgId = orgId;
        this.branchId = branchId;
    }
}
