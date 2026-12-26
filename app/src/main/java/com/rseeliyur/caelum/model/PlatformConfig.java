package com.rseeliyur.caelum.model;

import com.google.firebase.database.IgnoreExtraProperties;
import java.util.Map;

@IgnoreExtraProperties
public class PlatformConfig {
    public boolean maintenanceMode;
    public String maintenanceMessage;
    public int minSupportedVersionCode;
    public int latestVersionCode;
    public String updateUrl;
    public Map<String, Boolean> featureFlags;

    public PlatformConfig() {}
}
