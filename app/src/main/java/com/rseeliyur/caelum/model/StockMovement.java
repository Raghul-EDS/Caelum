package com.rseeliyur.caelum.model;

import com.google.firebase.database.IgnoreExtraProperties;

@IgnoreExtraProperties
public class StockMovement {
    public String moveId;
    public String itemId;
    public String type; // PURCHASE, SALE, ADJUST
    public double qtyDelta;
    public double unitCost;
    public long timestamp;
    public String refId;

    public StockMovement() {}

    public StockMovement(String moveId, String itemId, String type, double qtyDelta, double unitCost, long timestamp, String refId) {
        this.moveId = moveId;
        this.itemId = itemId;
        this.type = type;
        this.qtyDelta = qtyDelta;
        this.unitCost = unitCost;
        this.timestamp = timestamp;
        this.refId = refId;
    }
}
