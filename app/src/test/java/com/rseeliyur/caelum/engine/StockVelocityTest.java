package com.rseeliyur.caelum.engine;

import static org.junit.Assert.*;
import com.rseeliyur.caelum.model.Item;
import com.rseeliyur.caelum.model.Stock;
import org.junit.Test;

public class StockVelocityTest {

    @Test
    public void testReorderThresholdTrigger() {
        Item item = new Item();
        item.reorderLevel = 10;
        
        Stock stockLow = new Stock();
        stockLow.qtyOnHand = 5;
        
        Stock stockOk = new Stock();
        stockOk.qtyOnHand = 15;

        assertTrue(StockVelocityWatcher.isLowStock(stockLow, item));
        assertFalse(StockVelocityWatcher.isLowStock(stockOk, item));
    }

    @Test
    public void testDaysOfCoverMath() {
        double qty = 100;
        double consumption = 10; // 10 per day
        assertEquals(10.0, StockVelocityWatcher.calculateDaysOfCover(qty, consumption), 0.001);
        
        assertEquals(999, StockVelocityWatcher.calculateDaysOfCover(qty, 0), 0.001);
    }

    @Test
    public void testAlertDeduplicationKey() {
        String key1 = StockVelocityWatcher.getAlertKey("org1", "br1", "item1", "LOW");
        String key2 = StockVelocityWatcher.getAlertKey("org1", "br1", "item1", "LOW");
        String key3 = StockVelocityWatcher.getAlertKey("org1", "br1", "item2", "LOW");

        assertEquals(key1, key2);
        assertNotEquals(key1, key3);
    }
}
