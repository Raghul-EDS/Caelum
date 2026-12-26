package com.rseeliyur.caelum.model;

import com.google.firebase.database.IgnoreExtraProperties;

@IgnoreExtraProperties
public class Stock {
    public double qtyOnHand;
    public double avgCost;
    public double reservedQty;
    public long lastUpdatedAt;
    public String lastTxId;

    public Stock() {}

    public Stock(double qtyOnHand, double avgCost, double reservedQty, long lastUpdatedAt, String lastTxId) {
        this.qtyOnHand = qtyOnHand;
        this.avgCost = avgCost;
        this.reservedQty = reservedQty;
        this.lastUpdatedAt = lastUpdatedAt;
        this.lastTxId = lastTxId;
    }
}
