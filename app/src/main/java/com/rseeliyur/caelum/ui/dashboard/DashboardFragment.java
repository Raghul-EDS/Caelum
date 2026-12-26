package com.rseeliyur.caelum.ui.dashboard;

import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.github.mikephil.charting.charts.LineChart;
import com.github.mikephil.charting.components.Legend;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.rseeliyur.caelum.R;
import com.rseeliyur.caelum.databinding.FragmentDashboardBinding;
import com.rseeliyur.caelum.model.Organization;
import com.rseeliyur.caelum.print.PdfPrintService;
import com.rseeliyur.caelum.ui.common.RecentDocumentAdapter;
import com.rseeliyur.caelum.util.AccessControl;
import com.rseeliyur.caelum.util.FormatUtil;
import com.rseeliyur.caelum.util.SessionManager;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class DashboardFragment extends Fragment {

    private FragmentDashboardBinding binding;
    private DashboardViewModel viewModel;
    private RecentDocumentAdapter recentAdapter;
    private List<Organization.Branch> cachedBranches = new ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentDashboardBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(DashboardViewModel.class);

        setupHeader();
        configureAccessControls();
        setupChartAppearance();
        setupRecentList();
        setupClickListeners();
        observeViewModel();
    }

    private void setupHeader() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String greeting = hour < 12 ? "Good Morning" : (hour < 17 ? "Good Afternoon" : "Good Evening");
        String userName = SessionManager.getInstance().getCurrentUser() != null
                ? SessionManager.getInstance().getCurrentUser().name : null;
        binding.tvGreeting.setText(userName != null && !userName.isEmpty()
                ? greeting + ", " + userName.split(" ")[0] : greeting);
        binding.chipBranchSelector.setText(SessionManager.getInstance().getSelectedBranchName());
        binding.tvOrgName.setText(SessionManager.getInstance().getOrgName());
    }

    private void setupRecentList() {
        recentAdapter = new RecentDocumentAdapter(doc -> {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle((doc.type != null ? doc.type : "Document") + " #" + FormatUtil.shortId(doc.docId))
                    .setMessage("Partner: " + FormatUtil.safe(doc.partnerId, "Walk-in")
                            + "\nDate: " + FormatUtil.dateTime(doc.date)
                            + "\nStatus: " + FormatUtil.safe(doc.status, "DRAFT")
                            + "\nTotal: " + FormatUtil.currency(doc.totalAmount))
                    .setNegativeButton("Close", null)
                    .setPositiveButton("Print PDF", (d, w) -> new PdfPrintService().printInvoice(requireContext(), doc))
                    .show();
        });
        binding.rvRecentActivity.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvRecentActivity.setAdapter(recentAdapter);
    }

    private void setupClickListeners() {
        binding.btnNewSale.setOnClickListener(v -> navigateIfAllowed(v, R.id.salesFragment));
        binding.btnNewPurchase.setOnClickListener(v -> navigateIfAllowed(v, R.id.purchaseFragment));
        binding.btnQuickInventory.setOnClickListener(v -> navigateIfAllowed(v, R.id.itemsFragment));
        binding.btnQuickReports.setOnClickListener(v -> navigateIfAllowed(v, R.id.reportsFragment));
        binding.cardAlertsBtn.setOnClickListener(v -> navigateIfAllowed(v, R.id.notificationsFragment));
        binding.btnReviewAlerts.setOnClickListener(v -> navigateIfAllowed(v, R.id.notificationsFragment));
        binding.cardLowStockKpi.setOnClickListener(v -> navigateIfAllowed(v, R.id.notificationsFragment));
        binding.tvViewLedger.setOnClickListener(v -> navigateIfAllowed(v, R.id.financeFragment));
        binding.chipBranchSelector.setOnClickListener(v -> showBranchSwitcher());
    }

    private void configureAccessControls() {
        SessionManager session = SessionManager.getInstance();
        boolean canSeeFinance = session.isAdmin() || session.canManageFinance();
        boolean canSeeInventory = session.canManageMasters() || session.canManageInventory();
        boolean canSeeRecentDocuments = session.canManageSales() || session.canManagePurchase();
        boolean canSeeAlerts = session.canManageInventory() || session.canManagePurchase()
                || session.canManageSales() || session.canManageMasters();
        boolean hasQuickActions = session.canManageSales() || session.canManagePurchase()
                || session.canManageMasters() || canSeeFinance;
        boolean canSeeMetrics = canSeeInventory || session.canManageUsers() || canSeeFinance;

        binding.cardFinancialSummary.setVisibility(canSeeFinance ? View.VISIBLE : View.GONE);
        binding.cardSalesTrend.setVisibility(canSeeFinance ? View.VISIBLE : View.GONE);
        binding.cardAlertsBtn.setVisibility(canSeeAlerts ? View.VISIBLE : View.GONE);
        binding.btnNewSale.setVisibility(session.canManageSales() ? View.VISIBLE : View.GONE);
        binding.btnNewPurchase.setVisibility(session.canManagePurchase() ? View.VISIBLE : View.GONE);
        binding.btnQuickInventory.setVisibility(session.canManageMasters() ? View.VISIBLE : View.GONE);
        binding.btnQuickReports.setVisibility(canSeeFinance ? View.VISIBLE : View.GONE);
        binding.quickActionsTitle.setVisibility(hasQuickActions ? View.VISIBLE : View.GONE);
        binding.quickActionsContainer.setVisibility(hasQuickActions ? View.VISIBLE : View.GONE);
        binding.cardLowStockBanner.setVisibility(canSeeInventory ? View.VISIBLE : View.GONE);
        binding.cardLowStockKpi.setVisibility(canSeeInventory ? View.VISIBLE : View.GONE);
        binding.cardInventoryValue.setVisibility(canSeeInventory || canSeeFinance ? View.VISIBLE : View.GONE);
        binding.cardTotalItems.setVisibility(canSeeInventory ? View.VISIBLE : View.GONE);
        binding.cardActiveUsers.setVisibility(session.canManageUsers() ? View.VISIBLE : View.GONE);
        binding.keyMetricsTitle.setVisibility(canSeeMetrics ? View.VISIBLE : View.GONE);
        binding.recentActivityHeader.setVisibility(canSeeRecentDocuments ? View.VISIBLE : View.GONE);
        binding.rvRecentActivity.setVisibility(canSeeRecentDocuments ? View.VISIBLE : View.GONE);
        if (!canSeeRecentDocuments) binding.cardEmptyActivity.setVisibility(View.GONE);
        binding.tvViewLedger.setVisibility(canSeeFinance ? View.VISIBLE : View.GONE);
        binding.chipBranchSelector.setEnabled(session.canSwitchBranch());
        binding.chipBranchSelector.setAlpha(session.canSwitchBranch() ? 1f : 0.72f);

        View[] quickActions = {
                binding.btnNewSale, binding.btnNewPurchase,
                binding.btnQuickInventory, binding.btnQuickReports
        };
        long delay = 0;
        for (View action : quickActions) {
            if (action.getVisibility() == View.VISIBLE) {
                action.setAlpha(0f);
                action.setTranslationY(8f);
                action.animate().alpha(1f).translationY(0f).setStartDelay(delay).setDuration(180).start();
                delay += 35;
            }
        }
    }

    private void navigateIfAllowed(View anchor, int destinationId) {
        if (!AccessControl.canAccess(destinationId, SessionManager.getInstance())) {
            android.widget.Toast.makeText(requireContext(), R.string.access_denied, android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        Navigation.findNavController(anchor).navigate(destinationId);
    }

    private void showBranchSwitcher() {
        if (!SessionManager.getInstance().canSwitchBranch()) return;
        if (cachedBranches.isEmpty()) {
            MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Branches")
                    .setMessage("No active branches are available yet.");
            if (SessionManager.getInstance().isAdmin()) {
                builder.setPositiveButton("Manage Branches", (d, w) -> {
                    if (getView() != null) navigateIfAllowed(getView(), R.id.branchManagerFragment);
                });
            }
            builder.setNegativeButton("Close", null).show();
            return;
        }
        String[] labels = new String[cachedBranches.size()];
        int checkedIndex = 0;
        String current = SessionManager.getInstance().getBranchId();
        for (int i = 0; i < cachedBranches.size(); i++) {
            Organization.Branch b = cachedBranches.get(i);
            labels[i] = FormatUtil.safe(b.name, b.branchId) + (b.code != null ? " (" + b.code + ")" : "");
            if (b.branchId != null && b.branchId.equals(current)) checkedIndex = i;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Switch Active Branch")
                .setSingleChoiceItems(labels, checkedIndex, (dialog, which) -> {
                    Organization.Branch picked = cachedBranches.get(which);
                    viewModel.switchBranch(picked.branchId, picked.name);
                    binding.chipBranchSelector.setText(FormatUtil.safe(picked.name, picked.branchId));
                    dialog.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void observeViewModel() {
        viewModel.getOrgName().observe(getViewLifecycleOwner(), name -> binding.tvOrgName.setText(name));

        viewModel.getTodaySales().observe(getViewLifecycleOwner(), sales ->
                binding.textViewTodaySales.setText(FormatUtil.currency(sales != null ? sales : 0.0)));

        viewModel.getTodayPurchases().observe(getViewLifecycleOwner(), purchases ->
                binding.tvTodayPurchases.setText(FormatUtil.currencyCompact(purchases != null ? purchases : 0.0)));

        viewModel.getTotalSales().observe(getViewLifecycleOwner(), total ->
                binding.tvTotalSales.setText(FormatUtil.currencyCompact(total != null ? total : 0.0)));

        viewModel.getInventoryValue().observe(getViewLifecycleOwner(), value ->
                binding.textViewInventoryValue.setText(FormatUtil.currencyCompact(value != null ? value : 0.0)));

        viewModel.getTotalItemsCount().observe(getViewLifecycleOwner(), count ->
                binding.tvTotalItems.setText(String.valueOf(count != null ? count : 0)));

        viewModel.getActiveUsersCount().observe(getViewLifecycleOwner(), count ->
                binding.tvActiveUsers.setText(String.valueOf(count != null ? count : 1)));

        viewModel.getLowStockCount().observe(getViewLifecycleOwner(), count -> {
            int c = count != null ? count : 0;
            binding.textViewLowStockCount.setText(String.valueOf(c));
            boolean canSeeInventory = SessionManager.getInstance().canManageMasters()
                    || SessionManager.getInstance().canManageInventory();
            if (c > 0 && canSeeInventory) {
                binding.cardLowStockBanner.setVisibility(View.VISIBLE);
                binding.tvLowStockBannerText.setText(c == 1
                        ? "1 item is at or below reorder level"
                        : c + " items are at or below reorder level");
            } else {
                binding.cardLowStockBanner.setVisibility(View.GONE);
            }
        });

        viewModel.getBranches().observe(getViewLifecycleOwner(), list -> {
            cachedBranches = list != null ? list : new ArrayList<>();
            binding.chipBranchSelector.setText(SessionManager.getInstance().getSelectedBranchName());
        });

        viewModel.getLastSyncedAt().observe(getViewLifecycleOwner(), ts -> {
            if (ts != null && ts > 0) {
                binding.tvSyncStatus.setText("Live · " + FormatUtil.time(ts));
            }
        });

        viewModel.getTrendPoints().observe(getViewLifecycleOwner(), this::renderTrendChart);

        viewModel.getRecentDocuments().observe(getViewLifecycleOwner(), docs -> {
            boolean canSeeRecentDocuments = SessionManager.getInstance().canManageSales()
                    || SessionManager.getInstance().canManagePurchase();
            if (!canSeeRecentDocuments) {
                binding.rvRecentActivity.setVisibility(View.GONE);
                binding.cardEmptyActivity.setVisibility(View.GONE);
                return;
            }
            boolean empty = docs == null || docs.isEmpty();
            binding.rvRecentActivity.setVisibility(empty ? View.GONE : View.VISIBLE);
            binding.cardEmptyActivity.setVisibility(empty ? View.VISIBLE : View.GONE);
            recentAdapter.submitList(docs);
        });
    }

    private void setupChartAppearance() {
        LineChart chart = binding.chartSalesTrend;
        int mutedColor = ContextCompat.getColor(requireContext(), R.color.caelum_text_secondary);
        int gridColor = ContextCompat.getColor(requireContext(), R.color.caelum_chart_grid);

        chart.getDescription().setEnabled(false);
        chart.setDrawGridBackground(false);
        chart.setTouchEnabled(true);
        chart.setDragEnabled(true);
        chart.setScaleEnabled(false);
        chart.setPinchZoom(false);
        chart.setNoDataText("Waiting for sales & purchase data...");
        chart.setNoDataTextColor(mutedColor);
        chart.setExtraOffsets(6f, 8f, 12f, 8f);

        XAxis xAxis = chart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setDrawGridLines(false);
        xAxis.setGranularity(1f);
        xAxis.setTextColor(mutedColor);
        xAxis.setTextSize(11f);
        xAxis.setAxisLineColor(gridColor);

        YAxis leftAxis = chart.getAxisLeft();
        leftAxis.setAxisMinimum(0f);
        leftAxis.setTextColor(mutedColor);
        leftAxis.setTextSize(11f);
        leftAxis.setGridColor(gridColor);
        leftAxis.setDrawAxisLine(false);

        chart.getAxisRight().setEnabled(false);

        Legend legend = chart.getLegend();
        legend.setTextColor(mutedColor);
        legend.setTextSize(11f);
        legend.setForm(Legend.LegendForm.CIRCLE);
        legend.setVerticalAlignment(Legend.LegendVerticalAlignment.TOP);
        legend.setHorizontalAlignment(Legend.LegendHorizontalAlignment.LEFT);
    }

    private void renderTrendChart(List<DashboardViewModel.DailyTrendPoint> points) {
        if (binding == null || points == null || points.isEmpty()) return;
        LineChart chart = binding.chartSalesTrend;

        List<Entry> salesEntries = new ArrayList<>();
        List<Entry> purchaseEntries = new ArrayList<>();
        List<String> labels = new ArrayList<>();

        for (int i = 0; i < points.size(); i++) {
            DashboardViewModel.DailyTrendPoint p = points.get(i);
            salesEntries.add(new Entry(i, p.sales));
            purchaseEntries.add(new Entry(i, p.purchases));
            labels.add(p.dayLabel);
        }

        int salesColor = ContextCompat.getColor(requireContext(), R.color.md_theme_primary);
        int purchaseColor = ContextCompat.getColor(requireContext(), R.color.caelum_success);

        LineDataSet salesSet = new LineDataSet(salesEntries, "Sales");
        salesSet.setColor(salesColor);
        salesSet.setLineWidth(2.6f);
        salesSet.setCircleColor(salesColor);
        salesSet.setCircleRadius(4f);
        salesSet.setDrawCircleHole(true);
        salesSet.setCircleHoleColor(ContextCompat.getColor(requireContext(), R.color.caelum_card_bg));
        salesSet.setDrawValues(false);
        salesSet.setDrawFilled(true);
        salesSet.setFillColor(salesColor);
        salesSet.setFillAlpha(34);
        salesSet.setMode(LineDataSet.Mode.CUBIC_BEZIER);

        LineDataSet purchaseSet = new LineDataSet(purchaseEntries, "Purchases");
        purchaseSet.setColor(purchaseColor);
        purchaseSet.setLineWidth(2.2f);
        purchaseSet.setCircleColor(purchaseColor);
        purchaseSet.setCircleRadius(3.5f);
        purchaseSet.setDrawCircleHole(true);
        purchaseSet.setCircleHoleColor(ContextCompat.getColor(requireContext(), R.color.caelum_card_bg));
        purchaseSet.setDrawValues(false);
        purchaseSet.setDrawFilled(true);
        purchaseSet.setFillColor(purchaseColor);
        purchaseSet.setFillAlpha(22);
        purchaseSet.setMode(LineDataSet.Mode.CUBIC_BEZIER);

        chart.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        LineData data = new LineData(salesSet, purchaseSet);
        data.setHighlightEnabled(true);
        chart.setData(data);
        chart.setBackgroundColor(Color.TRANSPARENT);
        chart.animateX(450);
        chart.invalidate();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
