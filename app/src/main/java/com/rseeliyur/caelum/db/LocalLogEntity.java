package com.rseeliyur.caelum.db;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "app_logs")
public class LocalLogEntity {
    @PrimaryKey
    @NonNull
    public String logId;
    public long timestamp;
    @NonNull
    public String jsonPayload;
    public boolean uploaded;

    public LocalLogEntity(@NonNull String logId, long timestamp, @NonNull String jsonPayload, boolean uploaded) {
        this.logId = logId;
        this.timestamp = timestamp;
        this.jsonPayload = jsonPayload;
        this.uploaded = uploaded;
    }
}
