package com.rseeliyur.caelum.model;

import com.google.firebase.database.IgnoreExtraProperties;

@IgnoreExtraProperties
public class PostingLock {
    public String type; // PURCHASE, SALE, ADJUST
    public String docId;
    public long createdAt;
    public String createdBy;

    public PostingLock() {}

    public PostingLock(String type, String docId, long createdAt, String createdBy) {
        this.type = type;
        this.docId = docId;
        this.createdAt = createdAt;
        this.createdBy = createdBy;
    }
}
