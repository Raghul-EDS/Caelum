package com.rseeliyur.caelum.db;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "drafts")
public class DraftEntity {
    @PrimaryKey
    @NonNull
    public String draftId;
    public String type; // PURCHASE, SALE
    public String jsonContent;
    public long updatedAt;

    public DraftEntity(@NonNull String draftId, String type, String jsonContent, long updatedAt) {
        this.draftId = draftId;
        this.type = type;
        this.jsonContent = jsonContent;
        this.updatedAt = updatedAt;
    }
}
