package com.rseeliyur.caelum.model;

import com.google.firebase.database.IgnoreExtraProperties;
import java.util.List;

@IgnoreExtraProperties
public class Document {
    public String docId;
    public String type; // PURCHASE, SALE
    public long date;
    public String partnerId; // supplierId or customerId
    public String status; // DRAFT, POSTED, VOID
    public String postingId;
    public List<DocumentLine> lines;
    public double totalAmount;

    public Document() {}

    public static class DocumentLine {
        public String itemId;
        public String itemName;
        public double quantity;
        public double unitPrice;
        public double taxRate;
        public double lineTotal;

        public DocumentLine() {}
    }
}
