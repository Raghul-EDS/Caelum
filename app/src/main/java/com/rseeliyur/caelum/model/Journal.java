package com.rseeliyur.caelum.model;

import com.google.firebase.database.IgnoreExtraProperties;
import java.util.List;

@IgnoreExtraProperties
public class Journal {
    public String journalId;
    public long date;
    public String refType; // PURCHASE, SALE, ADJUST
    public String refId;
    public String memo;
    public List<JournalLine> lines;

    public Journal() {}

    public Journal(String journalId, long date, String refType, String refId, String memo, List<JournalLine> lines) {
        this.journalId = journalId;
        this.date = date;
        this.refType = refType;
        this.refId = refId;
        this.memo = memo;
        this.lines = lines;
    }

    public static class JournalLine {
        public String accountCode;
        public double debit;
        public double credit;

        public JournalLine() {}

        public JournalLine(String accountCode, double debit, double credit) {
            this.accountCode = accountCode;
            this.debit = debit;
            this.credit = credit;
        }
    }
}
