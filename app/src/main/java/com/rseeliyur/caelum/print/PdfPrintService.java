package com.rseeliyur.caelum.print;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;
import android.print.PrintManager;

import com.rseeliyur.caelum.model.Document;
import com.rseeliyur.caelum.util.FormatUtil;
import com.rseeliyur.caelum.util.SessionManager;

import java.io.FileOutputStream;
import java.io.IOException;
import java.util.List;

public class PdfPrintService implements PrintService {

    @Override
    public void printInvoice(Context context, Document document) {
        if (context == null || document == null) return;
        PrintManager printManager = (PrintManager) context.getSystemService(Context.PRINT_SERVICE);
        if (printManager == null) return;

        String jobName = "Caelum_" + FormatUtil.safe(document.type, "DOC") + "_" + FormatUtil.shortId(document.docId);

        printManager.print(jobName, new PrintDocumentAdapter() {
            @Override
            public void onLayout(PrintAttributes oldAttributes, PrintAttributes newAttributes,
                                 CancellationSignal cancellationSignal, LayoutResultCallback callback, Bundle extras) {
                if (cancellationSignal.isCanceled()) {
                    callback.onLayoutCancelled();
                    return;
                }
                PrintDocumentInfo info = new PrintDocumentInfo.Builder(jobName + ".pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(1)
                        .build();
                callback.onLayoutFinished(info, true);
            }

            @Override
            public void onWrite(PageRange[] pages, ParcelFileDescriptor destination,
                                CancellationSignal cancellationSignal, WriteResultCallback callback) {
                PdfDocument pdfDocument = new PdfDocument();
                PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(595, 842, 1).create();
                PdfDocument.Page page = pdfDocument.startPage(pageInfo);
                Canvas canvas = page.getCanvas();

                Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

                // Top Brand Header Band
                paint.setColor(Color.parseColor("#1D4ED8"));
                canvas.drawRect(0, 0, 595, 110, paint);

                paint.setColor(Color.WHITE);
                paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                paint.setTextSize(24);
                canvas.drawText(SessionManager.getInstance().getOrgName(), 40, 52, paint);

                paint.setTextSize(11);
                paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
                paint.setColor(Color.parseColor("#DBEAFE"));
                canvas.drawText("Branch: " + SessionManager.getInstance().getSelectedBranchName(), 40, 74, paint);

                String docTitle = "PURCHASE".equals(document.type) ? "PURCHASE ORDER" : "TAX INVOICE";
                paint.setColor(Color.WHITE);
                paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                paint.setTextSize(16);
                paint.setTextAlign(Paint.Align.RIGHT);
                canvas.drawText(docTitle, 555, 50, paint);
                paint.setTextSize(11);
                paint.setTypeface(Typeface.DEFAULT);
                canvas.drawText("#" + FormatUtil.shortId(document.docId), 555, 70, paint);
                canvas.drawText("Status: " + FormatUtil.safe(document.status, "DRAFT"), 555, 88, paint);
                paint.setTextAlign(Paint.Align.LEFT);

                // Meta Card
                paint.setColor(Color.parseColor("#F1F5F9"));
                canvas.drawRoundRect(new RectF(40, 132, 555, 198), 10, 10, paint);

                paint.setColor(Color.parseColor("#64748B"));
                paint.setTextSize(10);
                paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                canvas.drawText("PURCHASE".equals(document.type) ? "SUPPLIER" : "BILLED TO", 58, 154, paint);
                canvas.drawText("DATE", 350, 154, paint);

                paint.setColor(Color.parseColor("#0F172A"));
                paint.setTextSize(13);
                canvas.drawText(FormatUtil.safe(document.partnerId, "Walk-in"), 58, 178, paint);
                paint.setTypeface(Typeface.DEFAULT);
                canvas.drawText(FormatUtil.dateTime(document.date), 350, 178, paint);

                // Table Header
                int y = 236;
                paint.setColor(Color.parseColor("#E2E8F0"));
                canvas.drawRect(40, y - 18, 555, y + 10, paint);
                paint.setColor(Color.parseColor("#334155"));
                paint.setTextSize(10);
                paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                canvas.drawText("ITEM", 52, y, paint);
                paint.setTextAlign(Paint.Align.RIGHT);
                canvas.drawText("QTY", 330, y, paint);
                canvas.drawText("RATE", 430, y, paint);
                canvas.drawText("TOTAL", 543, y, paint);
                paint.setTextAlign(Paint.Align.LEFT);

                y += 30;
                paint.setTypeface(Typeface.DEFAULT);
                paint.setTextSize(11);
                if (document.lines != null) {
                    for (Document.DocumentLine line : document.lines) {
                        if (y > 720) break;
                        paint.setColor(Color.parseColor("#0F172A"));
                        canvas.drawText(FormatUtil.safe(line.itemName, line.itemId), 52, y, paint);
                        paint.setTextAlign(Paint.Align.RIGHT);
                        canvas.drawText(FormatUtil.qty(line.quantity), 330, y, paint);
                        canvas.drawText(FormatUtil.currency(line.unitPrice), 430, y, paint);
                        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                        canvas.drawText(FormatUtil.currency(line.lineTotal), 543, y, paint);
                        paint.setTypeface(Typeface.DEFAULT);
                        paint.setTextAlign(Paint.Align.LEFT);

                        paint.setColor(Color.parseColor("#E2E8F0"));
                        canvas.drawLine(40, y + 10, 555, y + 10, paint);
                        y += 28;
                    }
                }

                // Grand Total Box
                y += 20;
                paint.setColor(Color.parseColor("#DBEAFE"));
                canvas.drawRoundRect(new RectF(320, y, 555, y + 54), 10, 10, paint);
                paint.setColor(Color.parseColor("#1E3A8A"));
                paint.setTextSize(11);
                paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                canvas.drawText("GRAND TOTAL", 340, y + 24, paint);
                paint.setTextSize(18);
                paint.setTextAlign(Paint.Align.RIGHT);
                canvas.drawText(FormatUtil.currency(document.totalAmount), 538, y + 36, paint);
                paint.setTextAlign(Paint.Align.LEFT);

                // Footer
                paint.setColor(Color.parseColor("#94A3B8"));
                paint.setTextSize(9);
                paint.setTypeface(Typeface.DEFAULT);
                canvas.drawText("Generated by Caelum ERP · " + FormatUtil.dateTime(System.currentTimeMillis()), 40, 810, paint);

                pdfDocument.finishPage(page);

                try {
                    pdfDocument.writeTo(new FileOutputStream(destination.getFileDescriptor()));
                } catch (IOException e) {
                    callback.onWriteFailed(e.toString());
                    return;
                } finally {
                    pdfDocument.close();
                }
                callback.onWriteFinished(new PageRange[]{PageRange.ALL_PAGES});
            }
        }, null);
    }

    public void printSummaryReport(Context context, String reportTitle, List<String[]> rows) {
        if (context == null || rows == null) return;
        PrintManager printManager = (PrintManager) context.getSystemService(Context.PRINT_SERVICE);
        if (printManager == null) return;

        String jobName = "Caelum_Report_" + System.currentTimeMillis();
        printManager.print(jobName, new PrintDocumentAdapter() {
            @Override
            public void onLayout(PrintAttributes oldAttributes, PrintAttributes newAttributes,
                                 CancellationSignal cancellationSignal, LayoutResultCallback callback, Bundle extras) {
                if (cancellationSignal.isCanceled()) {
                    callback.onLayoutCancelled();
                    return;
                }
                PrintDocumentInfo info = new PrintDocumentInfo.Builder(jobName + ".pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(1)
                        .build();
                callback.onLayoutFinished(info, true);
            }

            @Override
            public void onWrite(PageRange[] pages, ParcelFileDescriptor destination,
                                CancellationSignal cancellationSignal, WriteResultCallback callback) {
                PdfDocument pdfDocument = new PdfDocument();
                PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(595, 842, 1).create();
                PdfDocument.Page page = pdfDocument.startPage(pageInfo);
                Canvas canvas = page.getCanvas();
                Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

                paint.setColor(Color.parseColor("#1D4ED8"));
                canvas.drawRect(0, 0, 595, 88, paint);

                paint.setColor(Color.WHITE);
                paint.setTextSize(20);
                paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                canvas.drawText(reportTitle, 40, 44, paint);
                paint.setTextSize(11);
                paint.setTypeface(Typeface.DEFAULT);
                paint.setColor(Color.parseColor("#DBEAFE"));
                canvas.drawText(SessionManager.getInstance().getOrgName() + " · " + FormatUtil.dateTime(System.currentTimeMillis()), 40, 66, paint);

                int y = 128;
                for (String[] row : rows) {
                    if (y > 790) break;
                    paint.setColor(Color.parseColor("#0F172A"));
                    paint.setTextSize(12);
                    paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    canvas.drawText(row.length > 0 ? row[0] : "", 40, y, paint);
                    paint.setTextAlign(Paint.Align.RIGHT);
                    paint.setColor(Color.parseColor("#2563EB"));
                    canvas.drawText(row.length > 1 ? row[1] : "", 555, y, paint);
                    paint.setTextAlign(Paint.Align.LEFT);
                    paint.setColor(Color.parseColor("#E2E8F0"));
                    canvas.drawLine(40, y + 10, 555, y + 10, paint);
                    y += 30;
                }

                pdfDocument.finishPage(page);
                try {
                    pdfDocument.writeTo(new FileOutputStream(destination.getFileDescriptor()));
                } catch (IOException e) {
                    callback.onWriteFailed(e.toString());
                    return;
                } finally {
                    pdfDocument.close();
                }
                callback.onWriteFinished(new PageRange[]{PageRange.ALL_PAGES});
            }
        }, null);
    }
}
