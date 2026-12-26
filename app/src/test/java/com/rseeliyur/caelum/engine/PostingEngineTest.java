package com.rseeliyur.caelum.engine;

import static org.junit.Assert.*;
import com.rseeliyur.caelum.model.Journal;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class PostingEngineTest {

    @Test
    public void testBalancedJournal() {
        List<Journal.JournalLine> lines = new ArrayList<>();
        lines.add(new Journal.JournalLine("101", 100.0, 0.0));
        lines.add(new Journal.JournalLine("201", 0.0, 100.0));
        assertTrue(PostingEngine.isJournalBalanced(lines));
    }

    @Test
    public void testUnbalancedJournal() {
        List<Journal.JournalLine> lines = new ArrayList<>();
        lines.add(new Journal.JournalLine("101", 100.0, 0.0));
        lines.add(new Journal.JournalLine("201", 0.0, 99.9));
        assertFalse(PostingEngine.isJournalBalanced(lines));
    }

    @Test
    public void testMovingAverageCostCalculation() {
        double newAvgCost = PostingEngine.calculateNewAvgCost(10, 50.0, 5, 80.0);
        assertEquals(60.0, newAvgCost, 0.001);
    }

    @Test
    public void testAdjustDeltaCalculation() {
        assertEquals(5.0, PostingEngine.calculateAdjustDelta(10.0, 15.0), 0.001);
        assertEquals(-4.0, PostingEngine.calculateAdjustDelta(10.0, 6.0), 0.001);
        assertEquals(0.0, PostingEngine.calculateAdjustDelta(10.0, 10.0), 0.001);
    }

    @Test
    public void testEmptyJournalIsNotBalanced() {
        assertFalse(PostingEngine.isJournalBalanced(new ArrayList<>()));
        assertFalse(PostingEngine.isJournalBalanced(null));
    }
}
