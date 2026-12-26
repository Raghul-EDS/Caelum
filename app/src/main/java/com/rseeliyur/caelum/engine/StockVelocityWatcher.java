package com.rseeliyur.caelum.engine;

import com.rseeliyur.caelum.model.Item;
import com.rseeliyur.caelum.model.Stock;

public class StockVelocityWatcher {

    public static boolean isLowStock(Stock stock, Item item) {
        return stock.qtyOnHand <= item.reorderLevel;
    }

    public static double calculateDaysOfCover(double qtyOnHand, double avgDailyConsumption) {
        if (avgDailyConsumption <= 0) return 999; // Infinite cover
        return qtyOnHand / avgDailyConsumption;
    }

    public static String getAlertKey(String orgId, String branchId, String itemId, String alertType) {
        return orgId + "_" + branchId + "_" + itemId + "_" + alertType;
    }
}
