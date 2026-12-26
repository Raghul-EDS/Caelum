package com.rseeliyur.caelum.print;

import android.content.Context;
import com.rseeliyur.caelum.model.Document;

public interface PrintService {
    void printInvoice(Context context, Document document);
}
