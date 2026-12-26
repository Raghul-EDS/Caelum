package com.rseeliyur.caelum.ui.sales;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;
import com.rseeliyur.caelum.R;
import com.rseeliyur.caelum.databinding.FragmentSalesBinding;
import com.rseeliyur.caelum.engine.SyncQueueManager;
import com.rseeliyur.caelum.model.Document;
import com.rseeliyur.caelum.model.Item;
import com.rseeliyur.caelum.print.PdfPrintService;
import com.rseeliyur.caelum.repository.ItemRepository;
import com.rseeliyur.caelum.ui.common.DocumentLineAdapter;
import com.rseeliyur.caelum.ui.common.ItemPickerBottomSheet;
import com.rseeliyur.caelum.ui.common.QuickPosItemAdapter;
import com.rseeliyur.caelum.ui.common.RecentDocumentAdapter;
import com.rseeliyur.caelum.util.AccessControl;
import com.rseeliyur.caelum.util.FormatUtil;
import com.rseeliyur.caelum.util.SessionManager;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class SalesFragment extends Fragment {

    private FragmentSalesBinding binding;
    private SalesViewModel viewModel;
    private DocumentLineAdapter adapter;
    private QuickPosItemAdapter quickAdapter;
    private RecentDocumentAdapter historyAdapter;
    private ItemRepository itemRepository;
    private SyncQueueManager syncQueue;
    private List<Item> catalogItems = new ArrayList<>();

    private final ActivityResultLauncher<ScanOptions> barcodeLauncher =
            registerForActivityResult(new ScanContract(), result -> {
                if (result.getContents() != null) {
                    handleBarcodeScanned(result.getContents().trim());
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentSalesBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (AccessControl.redirectIfDenied(this, R.id.salesFragment)) return;
        viewModel = new ViewModelProvider(this).get(SalesViewModel.class);
        itemRepository = new ItemRepository();
        syncQueue = SyncQueueManager.getInstance(requireContext());

        adapter = new DocumentLineAdapter(new DocumentLineAdapter.OnLineActionListener() {
            @Override public void onQtyChange(String itemId, double delta) { viewModel.updateLineQty(itemId, delta); }
            @Override public void onRemove(String itemId) { viewModel.removeLine(itemId); }
        });
        binding.recyclerViewLines.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.recyclerViewLines.setAdapter(adapter);

        quickAdapter = new QuickPosItemAdapter(false, item ->
                viewModel.addLine(item.itemId, item.name, 1.0, item.salePrice, item.taxRate));
        binding.rvQuickItems.setLayoutManager(new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));
        binding.rvQuickItems.setAdapter(quickAdapter);

        historyAdapter = new RecentDocumentAdapter(this::showDocumentActions);
        binding.rvHistory.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.rvHistory.setAdapter(historyAdapter);

        binding.tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                boolean isEntry = tab.getPosition() == 0;
                binding.containerEntry.setVisibility(isEntry ? View.VISIBLE : View.GONE);
                binding.containerHistory.setVisibility(isEntry ? View.GONE : View.VISIBLE);
            }
            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });

        observeViewModel();

        binding.fabAddLine.setOnClickListener(v -> showItemPicker());
        binding.btnScanBarcode.setOnClickListener(v -> {
            ScanOptions opts = new ScanOptions();
            opts.setPrompt("Scan product barcode to add to sale");
            opts.setBeepEnabled(true);
            opts.setOrientationLocked(true);
            barcodeLauncher.launch(opts);
        });
        binding.btnClear.setOnClickListener(v -> viewModel.clearLines());
        binding.btnPost.setOnClickListener(v -> instantCheckout(false));
        binding.btnPostAndPrint.setOnClickListener(v -> instantCheckout(true));
        binding.tvSyncPill.setOnClickListener(v -> flushSyncQueue());
    }

    private void handleBarcodeScanned(String code) {
        for (Item item : catalogItems) {
            if ((item.barcode != null && item.barcode.equalsIgnoreCase(code))
                    || (item.sku != null && item.sku.equalsIgnoreCase(code))) {
                viewModel.addLine(item.itemId, item.name, 1.0, item.salePrice, item.taxRate);
                Toast.makeText(getContext(), "Added " + item.name, Toast.LENGTH_SHORT).show();
                return;
            }
        }
        Toast.makeText(getContext(), "No product found for code: " + code, Toast.LENGTH_SHORT).show();
    }

    private void instantCheckout(boolean printImmediately) {
        List<Document.DocumentLine> lines = viewModel.getLines().getValue();
        if (lines == null || lines.isEmpty()) {
            Toast.makeText(getContext(), "Tap an item first to create a sale", Toast.LENGTH_SHORT).show();
            return;
        }
        String orgId = SessionManager.getInstance().getOrgId();
        String branchId = SessionManager.getInstance().getBranchId();
        if (orgId == null || branchId == null) {
            Toast.makeText(getContext(), "No active branch selected", Toast.LENGTH_SHORT).show();
            return;
        }

        String customer = binding.editTextCustomer.getText() != null
                ? binding.editTextCustomer.getText().toString().trim() : "";
        if (customer.isEmpty()) customer = "Walk-in Customer";

        String userId = FirebaseAuth.getInstance().getUid();
        if (userId == null) userId = "anonymous";

        Document doc = new Document();
        doc.docId = UUID.randomUUID().toString();
        doc.type = "SALE";
        doc.date = System.currentTimeMillis();
        doc.partnerId = customer;
        doc.status = "POSTED";
        doc.postingId = "POST-" + doc.docId;
        doc.lines = new ArrayList<>(lines);
        doc.totalAmount = viewModel.getTotalAmount().getValue() != null ? viewModel.getTotalAmount().getValue() : 0.0;

        // 1. Instant local queue in Room (~2ms, works offline, zero wait for cashier!)
        syncQueue.enqueueDocument(doc, orgId, branchId, userId);

        // 2. Immediately clear cart for next customer
        viewModel.clearLines();
        binding.editTextCustomer.setText("Walk-in Customer");
        Toast.makeText(getContext(), "Sale saved · Syncing in background", Toast.LENGTH_SHORT).show();

        // 3. Optional one-tap instant print
        if (printImmediately && getContext() != null) {
            new PdfPrintService().printInvoice(requireContext(), doc);
        }
    }

    private void flushSyncQueue() {
        String orgId = SessionManager.getInstance().getOrgId();
        String branchId = SessionManager.getInstance().getBranchId();
        String userId = FirebaseAuth.getInstance().getUid();
        if (orgId != null && branchId != null) {
            syncQueue.flushNow(orgId, branchId, userId != null ? userId : "anonymous");
        }
    }

    private void observeViewModel() {
        itemRepository.getAllItems().observe(getViewLifecycleOwner(), items -> {
            List<Item> active = new ArrayList<>();
            if (items != null) {
                for (Item i : items) {
                    if (i.active) active.add(i);
                }
            }
            catalogItems = active;
            quickAdapter.setItems(active);
        });

        viewModel.getLines().observe(getViewLifecycleOwner(), lines -> {
            boolean empty = lines == null || lines.isEmpty();
            binding.emptyCart.setVisibility(empty ? View.VISIBLE : View.GONE);
            binding.recyclerViewLines.setVisibility(empty ? View.GONE : View.VISIBLE);
            adapter.submitList(lines);
        });

        viewModel.getSubtotal().observe(getViewLifecycleOwner(), sub ->
                binding.tvSubtotal.setText("Sub: " + FormatUtil.currency(sub != null ? sub : 0.0)));

        viewModel.getTaxTotal().observe(getViewLifecycleOwner(), tax ->
                binding.tvTax.setText("Tax: " + FormatUtil.currency(tax != null ? tax : 0.0)));

        viewModel.getTotalAmount().observe(getViewLifecycleOwner(), total ->
                binding.textViewTotal.setText(FormatUtil.currency(total != null ? total : 0.0)));

        viewModel.getRecentSales().observe(getViewLifecycleOwner(), docs -> {
            boolean empty = docs == null || docs.isEmpty();
            binding.tvEmptyHistory.setVisibility(empty ? View.VISIBLE : View.GONE);
            binding.rvHistory.setVisibility(empty ? View.GONE : View.VISIBLE);
            historyAdapter.submitList(docs);
        });

        syncQueue.getPendingCount().observe(getViewLifecycleOwner(), count -> updateSyncPill());
        syncQueue.getIsSyncing().observe(getViewLifecycleOwner(), syncing -> updateSyncPill());

        SessionManager.getInstance().getActiveBranchLive().observe(getViewLifecycleOwner(), branchId -> {
            if (branchId != null) viewModel.attachHistoryListener();
        });
    }

    private void updateSyncPill() {
        if (binding == null || getContext() == null) return;
        boolean syncing = Boolean.TRUE.equals(syncQueue.getIsSyncing().getValue());
        int pending = syncQueue.getPendingCount().getValue() != null ? syncQueue.getPendingCount().getValue() : 0;

        if (syncing) {
            binding.tvSyncPill.setText("⟳ Syncing...");
            binding.tvSyncPill.setBackgroundResource(R.drawable.bg_badge_info);
            binding.tvSyncPill.setTextColor(ContextCompat.getColor(requireContext(), R.color.caelum_on_info_container));
        } else if (pending > 0) {
            binding.tvSyncPill.setText("↑ " + pending + " queued");
            binding.tvSyncPill.setBackgroundResource(R.drawable.bg_badge_warning);
            binding.tvSyncPill.setTextColor(ContextCompat.getColor(requireContext(), R.color.caelum_on_warning_container));
        } else {
            binding.tvSyncPill.setText("● Synced");
            binding.tvSyncPill.setBackgroundResource(R.drawable.bg_badge_success);
            binding.tvSyncPill.setTextColor(ContextCompat.getColor(requireContext(), R.color.caelum_on_success_container));
        }
    }

    private void showDocumentActions(Document doc) {
        String userId = FirebaseAuth.getInstance().getUid();
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Invoice #" + FormatUtil.shortId(doc.docId))
                .setMessage("Customer: " + FormatUtil.safe(doc.partnerId, "Walk-in")
                        + "\nDate: " + FormatUtil.dateTime(doc.date)
                        + "\nStatus: " + FormatUtil.safe(doc.status, "DRAFT")
                        + "\nTotal: " + FormatUtil.currency(doc.totalAmount))
                .setPositiveButton("Print PDF", (d, w) -> new PdfPrintService().printInvoice(requireContext(), doc))
                .setNegativeButton("Close", null);

        if ("POSTED".equals(doc.status) && (SessionManager.getInstance().getCurrentRole() == null || SessionManager.getInstance().canVoid())) {
            builder.setNeutralButton("Void Invoice", (d, w) ->
                    viewModel.voidDocument(doc, userId != null ? userId : "anonymous"));
        }
        builder.show();
    }

    private void showItemPicker() {
        ItemPickerBottomSheet picker = new ItemPickerBottomSheet();
        picker.setOnItemClickListener(item ->
                viewModel.addLine(item.itemId, item.name, 1.0, item.salePrice, item.taxRate));
        picker.show(getChildFragmentManager(), "ItemPicker");
    }

    @Override
    public void onPause() {
        super.onPause();
        // Opportunistically flush any queued items when cashier leaves the screen
        if (syncQueue != null && syncQueue.getPendingCount().getValue() != null
                && syncQueue.getPendingCount().getValue() > 0) {
            flushSyncQueue();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (itemRepository != null) itemRepository.cleanup();
        binding = null;
    }
}
