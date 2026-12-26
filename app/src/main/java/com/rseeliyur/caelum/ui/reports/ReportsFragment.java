package com.rseeliyur.caelum.ui.reports;

import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.data.PieData;
import com.github.mikephil.charting.data.PieDataSet;
import com.github.mikephil.charting.data.PieEntry;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.rseeliyur.caelum.R;
import com.rseeliyur.caelum.databinding.FragmentReportsBinding;
import com.rseeliyur.caelum.model.Document;
import com.rseeliyur.caelum.model.Item;
import com.rseeliyur.caelum.model.Stock;
import com.rseeliyur.caelum.util.AccessControl;
import com.rseeliyur.caelum.print.PdfPrintService;
import com.rseeliyur.caelum.util.FirebasePaths;
import com.rseeliyur.caelum.util.FirebaseUtil;
import com.rseeliyur.caelum.util.FormatUtil;
import com.rseeliyur.caelum.util.Logger;
import com.rseeliyur.caelum.util.SessionManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ReportsFragment extends Fragment {

    private static final String TAG = "ReportsFragment";
    private FragmentReportsBinding binding;

    private DatabaseReference salesRef, purchasesRef, itemsRef, stockRef;
    private ValueEventListener salesListener, purchasesListener, itemsListener, stockListener;

    private final List<Document> salesDocs = new ArrayList<>();
    private final List<Document> purchaseDocs = new ArrayList<>();
    private final Map<String, Item> itemsMap = new HashMap<>();
    private final Map<String, Stock> stockMap = new HashMap<>();

    private int selectedRangeDays = 7; // 1, 7, 30, or -1 for all time
    private double lastRevenue, lastPurchases, lastNetCash, lastAvgOrder, lastInvValue;
    private int lastSaleCount, lastPurchaseCount;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentReportsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (AccessControl.redirectIfDenied(this, R.id.reportsFragment)) return;

        binding.tvReportBranch.setText("Branch: " + SessionManager.getInstance().getSelectedBranchName() + " · Live");

        binding.chipGroupRange.setOnCheckedStateChangeListener((group, checkedIds) -> {
            int id = checkedIds.isEmpty() ? R.id.chip_7d : checkedIds.get(0);
            if (id == R.id.chip_today) selectedRangeDays = 1;
            else if (id == R.id.chip_30d) selectedRangeDays = 30;
            else if (id == R.id.chip_all) selectedRangeDays = -1;
            else selectedRangeDays = 7;
            recomputeReport();
        });

        binding.btnExportPdf.setOnClickListener(v -> exportPdf());

        attachListeners();

        SessionManager.getInstance().getActiveBranchLive().observe(getViewLifecycleOwner(), branchId -> {
            if (branchId != null && binding != null) {
                binding.tvReportBranch.setText("Branch: " + SessionManager.getInstance().getSelectedBranchName() + " · Live");
                detachListeners();
                attachListeners();
            }
        });
    }

    private void detachListeners() {
        if (salesRef != null && salesListener != null) salesRef.removeEventListener(salesListener);
        if (purchasesRef != null && purchasesListener != null) purchasesRef.removeEventListener(purchasesListener);
        if (itemsRef != null && itemsListener != null) itemsRef.removeEventListener(itemsListener);
        if (stockRef != null && stockListener != null) stockRef.removeEventListener(stockListener);
        salesListener = null;
        purchasesListener = null;
        itemsListener = null;
        stockListener = null;
    }

    private void attachListeners() {
        String orgId = SessionManager.getInstance().getOrgId();
        String branchId = SessionManager.getInstance().getBranchId();
        if (orgId == null || branchId == null) return;

        salesRef = FirebaseUtil.getDatabase().getReference(FirebasePaths.getSalesPath(orgId, branchId));
        purchasesRef = FirebaseUtil.getDatabase().getReference(FirebasePaths.getPurchasesPath(orgId, branchId));
        itemsRef = FirebaseUtil.getDatabase().getReference(FirebasePaths.getItemsPath(orgId));
        stockRef = FirebaseUtil.getDatabase().getReference(FirebasePaths.getStockPath(orgId, branchId));

        salesListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                salesDocs.clear();
                for (DataSnapshot ds : snapshot.getChildren()) {
                    Document d = ds.getValue(Document.class);
                    if (d != null) salesDocs.add(d);
                }
                recomputeReport();
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                Logger.e(TAG, "Sales fetch failed: " + error.getMessage());
            }
        };

        purchasesListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                purchaseDocs.clear();
                for (DataSnapshot ds : snapshot.getChildren()) {
                    Document d = ds.getValue(Document.class);
                    if (d != null) purchaseDocs.add(d);
                }
                recomputeReport();
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                Logger.e(TAG, "Purchases fetch failed: " + error.getMessage());
            }
        };

        itemsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                itemsMap.clear();
                for (DataSnapshot ds : snapshot.getChildren()) {
                    Item i = ds.getValue(Item.class);
                    if (i != null) itemsMap.put(ds.getKey(), i);
                }
                recomputeReport();
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                Logger.e(TAG, "Items fetch failed: " + error.getMessage());
            }
        };

        stockListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                stockMap.clear();
                for (DataSnapshot ds : snapshot.getChildren()) {
                    if ("__pendingPostingLocks".equals(ds.getKey())) continue;
                    Stock s = ds.getValue(Stock.class);
                    if (s != null) stockMap.put(ds.getKey(), s);
                }
                recomputeReport();
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                Logger.e(TAG, "Stock fetch failed: " + error.getMessage());
            }
        };

        salesRef.addValueEventListener(salesListener);
        purchasesRef.addValueEventListener(purchasesListener);
        itemsRef.addValueEventListener(itemsListener);
        stockRef.addValueEventListener(stockListener);
    }

    private void recomputeReport() {
        if (binding == null || getContext() == null) return;

        long cutoff = 0;
        if (selectedRangeDays > 0) {
            java.util.Calendar start = java.util.Calendar.getInstance();
            start.set(java.util.Calendar.HOUR_OF_DAY, 0);
            start.set(java.util.Calendar.MINUTE, 0);
            start.set(java.util.Calendar.SECOND, 0);
            start.set(java.util.Calendar.MILLISECOND, 0);
            start.add(java.util.Calendar.DAY_OF_YEAR, -(selectedRangeDays - 1));
            cutoff = start.getTimeInMillis();
        }

        double revenue = 0, purchases = 0;
        int saleCount = 0, purchaseCount = 0;
        Map<String, Double> productRevenue = new HashMap<>();

        for (Document doc : salesDocs) {
            if (!"POSTED".equals(doc.status) || doc.date < cutoff) continue;
            revenue += doc.totalAmount;
            saleCount++;
            if (doc.lines != null) {
                for (Document.DocumentLine l : doc.lines) {
                    String name = FormatUtil.safe(l.itemName, l.itemId);
                    productRevenue.put(name, productRevenue.getOrDefault(name, 0.0) + l.lineTotal);
                }
            }
        }

        for (Document doc : purchaseDocs) {
            if (!"POSTED".equals(doc.status) || doc.date < cutoff) continue;
            purchases += doc.totalAmount;
            purchaseCount++;
        }

        double netCash = revenue - purchases;
        double avgOrder = saleCount > 0 ? revenue / saleCount : 0.0;

        // Category stock valuation
        Map<String, Double> categoryValues = new HashMap<>();
        double invValue = 0;
        for (Map.Entry<String, Item> entry : itemsMap.entrySet()) {
            Item item = entry.getValue();
            Stock stock = stockMap.get(entry.getKey());
            if (stock != null && stock.qtyOnHand > 0) {
                double val = stock.qtyOnHand * (stock.avgCost > 0 ? stock.avgCost : item.purchasePrice);
                invValue += val;
                String cat = FormatUtil.safe(item.category, "General");
                categoryValues.put(cat, categoryValues.getOrDefault(cat, 0.0) + val);
            }
        }

        lastRevenue = revenue;
        lastPurchases = purchases;
        lastNetCash = netCash;
        lastAvgOrder = avgOrder;
        lastSaleCount = saleCount;
        lastPurchaseCount = purchaseCount;
        lastInvValue = invValue;

        binding.tvRptRevenue.setText(FormatUtil.currencyCompact(revenue));
        binding.tvRptSalesCount.setText(saleCount + (saleCount == 1 ? " invoice" : " invoices"));
        binding.tvRptPurchases.setText(FormatUtil.currencyCompact(purchases));
        binding.tvRptPurchaseCount.setText(purchaseCount + (purchaseCount == 1 ? " order" : " orders"));
        binding.tvRptNetCash.setText(FormatUtil.currencyCompact(netCash));
        binding.tvRptNetCash.setTextColor(ContextCompat.getColor(requireContext(),
                netCash >= 0 ? R.color.caelum_success : R.color.caelum_danger));
        binding.tvRptAvgOrder.setText(FormatUtil.currencyCompact(avgOrder));

        renderComparisonChart(revenue, purchases, Math.max(0, netCash));
        renderCategoryChart(categoryValues);
        renderTopProducts(productRevenue);
    }

    private void renderComparisonChart(double revenue, double purchases, double net) {
        int textColor = ContextCompat.getColor(requireContext(), R.color.caelum_text_secondary);
        int gridColor = ContextCompat.getColor(requireContext(), R.color.caelum_chart_grid);

        List<BarEntry> entries = new ArrayList<>();
        entries.add(new BarEntry(0, (float) revenue));
        entries.add(new BarEntry(1, (float) purchases));
        entries.add(new BarEntry(2, (float) net));

        BarDataSet set = new BarDataSet(entries, "Amount");
        set.setColors(
                ContextCompat.getColor(requireContext(), R.color.md_theme_primary),
                ContextCompat.getColor(requireContext(), R.color.caelum_violet),
                ContextCompat.getColor(requireContext(), R.color.caelum_success));
        set.setValueTextColor(ContextCompat.getColor(requireContext(), R.color.caelum_text_primary));
        set.setValueTextSize(11f);

        BarData data = new BarData(set);
        data.setBarWidth(0.55f);

        binding.chartComparison.getDescription().setEnabled(false);
        binding.chartComparison.getLegend().setEnabled(false);
        binding.chartComparison.setDrawGridBackground(false);
        binding.chartComparison.setFitBars(true);

        XAxis xAxis = binding.chartComparison.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setDrawGridLines(false);
        xAxis.setGranularity(1f);
        xAxis.setTextColor(textColor);
        xAxis.setValueFormatter(new IndexAxisValueFormatter(new String[]{"Sales", "Purchases", "Difference"}));

        binding.chartComparison.getAxisLeft().setAxisMinimum(0f);
        binding.chartComparison.getAxisLeft().setTextColor(textColor);
        binding.chartComparison.getAxisLeft().setGridColor(gridColor);
        binding.chartComparison.getAxisRight().setEnabled(false);

        binding.chartComparison.setData(data);
        binding.chartComparison.invalidate();
    }

    private void renderCategoryChart(Map<String, Double> categories) {
        if (categories.isEmpty()) {
            binding.chartCategories.clear();
            binding.chartCategories.setNoDataText("Add stock to visualize category distribution.");
            binding.chartCategories.setNoDataTextColor(ContextCompat.getColor(requireContext(), R.color.caelum_text_muted));
            return;
        }

        List<PieEntry> entries = new ArrayList<>();
        for (Map.Entry<String, Double> e : categories.entrySet()) {
            entries.add(new PieEntry(e.getValue().floatValue(), e.getKey()));
        }

        PieDataSet set = new PieDataSet(entries, "");
        set.setColors(
                Color.parseColor("#2563EB"),
                Color.parseColor("#059669"),
                Color.parseColor("#7C3AED"),
                Color.parseColor("#D97706"),
                Color.parseColor("#0891B2"),
                Color.parseColor("#DC2626"));
        set.setSliceSpace(3f);
        set.setValueTextColor(Color.WHITE);
        set.setValueTextSize(11f);

        PieData data = new PieData(set);
        binding.chartCategories.setData(data);
        binding.chartCategories.setUsePercentValues(false);
        binding.chartCategories.getDescription().setEnabled(false);
        binding.chartCategories.setDrawHoleEnabled(true);
        binding.chartCategories.setHoleColor(Color.TRANSPARENT);
        binding.chartCategories.setHoleRadius(56f);
        binding.chartCategories.setCenterText("Stock\nMix");
        binding.chartCategories.setCenterTextColor(ContextCompat.getColor(requireContext(), R.color.caelum_text_primary));
        binding.chartCategories.setCenterTextSize(13f);
        binding.chartCategories.getLegend().setTextColor(ContextCompat.getColor(requireContext(), R.color.caelum_text_secondary));
        binding.chartCategories.setEntryLabelColor(Color.TRANSPARENT);
        binding.chartCategories.invalidate();
    }

    private void renderTopProducts(Map<String, Double> productRevenue) {
        binding.containerTopItems.removeAllViews();
        if (productRevenue.isEmpty()) {
            binding.tvNoTopItems.setVisibility(View.VISIBLE);
            return;
        }
        binding.tvNoTopItems.setVisibility(View.GONE);

        List<Map.Entry<String, Double>> sorted = new ArrayList<>(productRevenue.entrySet());
        sorted.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        int limit = Math.min(sorted.size(), 5);
        double maxVal = sorted.get(0).getValue();

        int dp8 = (int) (8 * getResources().getDisplayMetrics().density);
        int dp12 = (int) (12 * getResources().getDisplayMetrics().density);

        for (int i = 0; i < limit; i++) {
            Map.Entry<String, Double> entry = sorted.get(i);
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp12;
            row.setLayoutParams(lp);

            LinearLayout header = new LinearLayout(requireContext());
            header.setOrientation(LinearLayout.HORIZONTAL);

            TextView name = new TextView(requireContext());
            name.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            name.setText((i + 1) + ". " + entry.getKey());
            name.setTextColor(ContextCompat.getColor(requireContext(), R.color.caelum_text_primary));
            name.setTextSize(13f);

            TextView amt = new TextView(requireContext());
            amt.setText(FormatUtil.currency(entry.getValue()));
            amt.setTextColor(ContextCompat.getColor(requireContext(), R.color.md_theme_primary));
            amt.setTextSize(13f);

            header.addView(name);
            header.addView(amt);
            row.addView(header);

            LinearProgressIndicator bar = new LinearProgressIndicator(requireContext());
            LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            barLp.topMargin = dp8 / 2;
            bar.setLayoutParams(barLp);
            bar.setMax(100);
            bar.setProgress(maxVal > 0 ? (int) Math.round((entry.getValue() / maxVal) * 100) : 0);
            bar.setTrackCornerRadius(dp8);
            bar.setIndicatorColor(ContextCompat.getColor(requireContext(), R.color.md_theme_primary));
            bar.setTrackColor(ContextCompat.getColor(requireContext(), R.color.caelum_stroke));
            row.addView(bar);

            binding.containerTopItems.addView(row);
        }
    }

    private void exportPdf() {
        String label = selectedRangeDays < 0 ? "All Time" : (selectedRangeDays + " Days");
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"Report Period", label});
        rows.add(new String[]{"Branch", SessionManager.getInstance().getSelectedBranchName()});
        rows.add(new String[]{"Total Sales Revenue", FormatUtil.currency(lastRevenue)});
        rows.add(new String[]{"Sales Invoices Count", String.valueOf(lastSaleCount)});
        rows.add(new String[]{"Total Purchases", FormatUtil.currency(lastPurchases)});
        rows.add(new String[]{"Purchase Orders Count", String.valueOf(lastPurchaseCount)});
        rows.add(new String[]{"Sales less purchases", FormatUtil.currency(lastNetCash)});
        rows.add(new String[]{"Average Sale Value", FormatUtil.currency(lastAvgOrder)});
        rows.add(new String[]{"Current Inventory Valuation", FormatUtil.currency(lastInvValue)});
        new PdfPrintService().printSummaryReport(requireContext(), "Caelum Executive Report", rows);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        detachListeners();
        binding = null;
    }
}
