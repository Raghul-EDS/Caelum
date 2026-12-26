package com.rseeliyur.caelum.model;

import com.google.firebase.database.IgnoreExtraProperties;

@IgnoreExtraProperties
public class Item {
    public String itemId;
    public String sku;
    public String barcode;
    public String name;
    public String category;
    public String imageUrl;
    public String unit;
    public double reorderLevel;
    public double purchasePrice;
    public double salePrice;
    public double taxRate;
    public boolean active;

    public Item() {}

    public Item(String itemId, String sku, String barcode, String name, String category, String imageUrl, String unit, double reorderLevel, double purchasePrice, double salePrice, double taxRate, boolean active) {
        this.itemId = itemId;
        this.sku = sku;
        this.barcode = barcode;
        this.name = name;
        this.category = category;
        this.imageUrl = imageUrl;
        this.unit = unit;
        this.reorderLevel = reorderLevel;
        this.purchasePrice = purchasePrice;
        this.salePrice = salePrice;
        this.taxRate = taxRate;
        this.active = active;
    }
}
