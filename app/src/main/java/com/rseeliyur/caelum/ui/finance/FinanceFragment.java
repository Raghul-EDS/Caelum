package com.rseeliyur.caelum.ui.finance;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.tabs.TabLayout;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.rseeliyur.caelum.R;
import com.rseeliyur.caelum.databinding.FragmentFinanceBinding;
import com.rseeliyur.caelum.databinding.ItemJournalRowBinding;
import com.rseeliyur.caelum.model.Journal;
import com.rseeliyur.caelum.model.StockMovement;
import com.rseeliyur.caelum.util.AccessControl;
import com.rseeliyur.caelum.util.FirebasePaths;
import com.rseeliyur.caelum.util.FirebaseUtil;
import com.rseeliyur.caelum.util.FormatUtil;
import com.rseeliyur.caelum.util.SessionManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class FinanceFragment extends Fragment {

    private static class LedgerRow {
        final String type;
        final long timestamp;
        final String title;
        final String details;
        final String amountText;
        final boolean isVoid;
        final boolean isPositive;

        LedgerRow(String type, long timestamp, String title, String details, String amountText, boolean isVoid, boolean isPositive) {
            this.type = type;
            this.timestamp = timestamp;
            this.title = title;
            this.details = details;
            this.amountText = amountText;
            this.isVoid = isVoid;
            this.isPositive = isPositive;
        }
    }

    private FragmentFinanceBinding binding;
    private DatabaseReference journalsRef, movesRef;
    private ValueEventListener journalsListener, movesListener;

    private final List<LedgerRow> journalRows = new ArrayList<>();
    private final List<LedgerRow> movementRows = new ArrayList<>();
    private LedgerAdapter adapter;
    private int activeTab = 0;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentFinanceBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (AccessControl.redirectIfDenied(this, R.id.financeFragment)) return;
        adapter = new LedgerAdapter();
        binding.rvLedger.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvLedger.setAdapter(adapter);

        binding.tabLedger.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                activeTab = tab.getPosition();
                refreshVisibleList();
            }
            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });

        loadLedger();

        SessionManager.getInstance().getActiveBranchLive().observe(getViewLifecycleOwner(), branchId -> {
            if (branchId != null) {
                detachLedgerListeners();
                loadLedger();
            }
        });
    }

    private void detachLedgerListeners() {
        if (journalsRef != null && journalsListener != null) journalsRef.removeEventListener(journalsListener);
        if (movesRef != null && movesListener != null) movesRef.removeEventListener(movesListener);
        journalsListener = null;
        movesListener = null;
    }

    private void loadLedger() {
        String orgId = SessionManager.getInstance().getOrgId();
        String branchId = SessionManager.getInstance().getBranchId();
        if (orgId == null || branchId == null) {
            refreshVisibleList();
            return;
        }

        journalsRef = FirebaseUtil.getDatabase().getReference(FirebasePaths.getJournalsPath(orgId, branchId));
        movesRef = FirebaseUtil.getDatabase().getReference(FirebasePaths.getStockMovementsPath(orgId, branchId));

        journalsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                journalRows.clear();
                double sumDebits = 0;
                double sumCredits = 0;
                List<Journal> journals = new ArrayList<>();
                for (DataSnapshot ds : snapshot.getChildren()) {
                    Journal j = ds.getValue(Journal.class);
                    if (j != null) journals.add(j);
                }
                Collections.sort(journals, (a, b) -> Long.compare(b.date, a.date));

                for (Journal j : journals) {
                    StringBuilder sb = new StringBuilder();
                    double jDebit = 0;
                    if (j.lines != null) {
                        for (Journal.JournalLine l : j.lines) {
                            sumDebits += l.debit;
                            sumCredits += l.credit;
                            jDebit += l.debit;
                            if (sb.length() > 0) sb.append("\n");
                            if (l.debit > 0) {
                                sb.append("DR  ").append(FormatUtil.accountName(l.accountCode)).append("  ").append(FormatUtil.currency(l.debit));
                            } else {
                                sb.append("CR  ").append(FormatUtil.accountName(l.accountCode)).append("  ").append(FormatUtil.currency(l.credit));
                            }
                        }
                    }
                    String type = FormatUtil.safe(j.refType, "ENTRY");
                    boolean isVoid = type.startsWith("VOID");
                    journalRows.add(new LedgerRow(type, j.date,
                            FormatUtil.safe(j.memo, "Journal #" + FormatUtil.shortId(j.journalId)),
                            sb.toString(),
                            FormatUtil.currency(jDebit),
                            isVoid, !isVoid));
                }

                if (binding != null) {
                    binding.tvTotalDebits.setText(FormatUtil.currencyCompact(sumDebits));
                    binding.tvTotalCredits.setText(FormatUtil.currencyCompact(sumCredits));
                    boolean balanced = Math.abs(sumDebits - sumCredits) < 0.01;
                    binding.tvBalanceBadge.setText(balanced ? "BALANCED" : "VARIANCE");
                    binding.tvBalanceBadge.setBackgroundResource(balanced ? R.drawable.bg_badge_success : R.drawable.bg_badge_danger);
                    binding.tvBalanceBadge.setTextColor(ContextCompat.getColor(requireContext(),
                            balanced ? R.color.caelum_on_success_container : R.color.caelum_on_danger_container));
                }
                refreshVisibleList();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };

        movesListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                movementRows.clear();
                List<StockMovement> moves = new ArrayList<>();
                for (DataSnapshot ds : snapshot.getChildren()) {
                    StockMovement m = ds.getValue(StockMovement.class);
                    if (m != null) moves.add(m);
                }
                Collections.sort(moves, (a, b) -> Long.compare(b.timestamp, a.timestamp));

                for (StockMovement m : moves) {
                    boolean positive = m.qtyDelta >= 0;
                    String deltaStr = (positive ? "+" : "") + FormatUtil.qty(m.qtyDelta) + " units";
                    movementRows.add(new LedgerRow(
                            FormatUtil.safe(m.type, "MOVE"),
                            m.timestamp,
                            "Item " + FormatUtil.shortId(m.itemId),
                            "Ref: #" + FormatUtil.shortId(m.refId) + " · Unit cost " + FormatUtil.currency(m.unitCost),
                            deltaStr,
                            m.type != null && m.type.startsWith("VOID"),
                            positive
                    ));
                }
                refreshVisibleList();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };

        journalsRef.addValueEventListener(journalsListener);
        movesRef.addValueEventListener(movesListener);
    }

    private void refreshVisibleList() {
        if (binding == null) return;
        List<LedgerRow> active = activeTab == 0 ? journalRows : movementRows;
        adapter.setItems(active);
        boolean empty = active.isEmpty();
        binding.rvLedger.setVisibility(empty ? View.GONE : View.VISIBLE);
        binding.emptyLedger.setVisibility(empty ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        detachLedgerListeners();
        binding = null;
    }

    private static class LedgerAdapter extends RecyclerView.Adapter<LedgerAdapter.Holder> {
        private List<LedgerRow> items = new ArrayList<>();

        void setItems(List<LedgerRow> list) {
            this.items = list != null ? list : new ArrayList<>();
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ItemJournalRowBinding b = ItemJournalRowBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
            return new Holder(b);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            LedgerRow row = items.get(position);
            holder.binding.tvEntryType.setText(row.type);
            holder.binding.tvEntryDate.setText(FormatUtil.dateTime(row.timestamp));
            holder.binding.tvEntryTitle.setText(row.title);
            holder.binding.tvEntryLines.setText(row.details);
            holder.binding.tvEntryAmount.setText(row.amountText);

            if (row.isVoid) {
                holder.binding.tvEntryType.setBackgroundResource(R.drawable.bg_badge_danger);
                holder.binding.tvEntryType.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.caelum_on_danger_container));
            } else if ("PURCHASE".equals(row.type)) {
                holder.binding.tvEntryType.setBackgroundResource(R.drawable.bg_badge_warning);
                holder.binding.tvEntryType.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.caelum_on_warning_container));
            } else {
                holder.binding.tvEntryType.setBackgroundResource(R.drawable.bg_badge_info);
                holder.binding.tvEntryType.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.caelum_on_info_container));
            }
            holder.binding.tvEntryAmount.setTextColor(ContextCompat.getColor(holder.itemView.getContext(),
                    row.isPositive ? R.color.caelum_success : R.color.caelum_danger));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class Holder extends RecyclerView.ViewHolder {
            final ItemJournalRowBinding binding;
            Holder(ItemJournalRowBinding binding) {
                super(binding.getRoot());
                this.binding = binding;
            }
        }
    }
}
