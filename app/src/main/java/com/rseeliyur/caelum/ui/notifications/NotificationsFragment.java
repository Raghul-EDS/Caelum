package com.rseeliyur.caelum.ui.notifications;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.rseeliyur.caelum.R;
import com.rseeliyur.caelum.databinding.FragmentNotificationsBinding;
import com.rseeliyur.caelum.databinding.ItemAlertRowBinding;
import com.rseeliyur.caelum.engine.StockWatchManager;
import com.rseeliyur.caelum.util.AccessControl;
import com.rseeliyur.caelum.util.SessionManager;

import java.util.ArrayList;
import java.util.List;

public class NotificationsFragment extends Fragment {

    private FragmentNotificationsBinding binding;
    private StockWatchManager watchManager;
    private AlertAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentNotificationsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (AccessControl.redirectIfDenied(this, R.id.notificationsFragment)) return;

        adapter = new AlertAdapter(entry -> {
            Bundle args = new Bundle();
            args.putString("prefillItemId", entry.itemId);
            args.putString("prefillItemName", entry.itemName);
            // Suggest restocking up to 2x reorder level
            double suggested = Math.max(1.0, (entry.reorderLevel * 2) - entry.qtyOnHand);
            args.putDouble("prefillQty", suggested);
            if (AccessControl.canAccess(R.id.purchaseFragment, SessionManager.getInstance())) {
                Navigation.findNavController(view).navigate(R.id.purchaseFragment, args);
            } else {
                android.widget.Toast.makeText(requireContext(), R.string.access_denied, android.widget.Toast.LENGTH_SHORT).show();
            }
        }, SessionManager.getInstance().canManagePurchase());
        binding.rvAlerts.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvAlerts.setAdapter(adapter);

        watchManager = new StockWatchManager();
        watchManager.getAlertEntries().observe(getViewLifecycleOwner(), entries -> {
            List<StockWatchManager.AlertEntry> list = entries != null ? entries : new ArrayList<>();
            int critical = 0;
            int warning = 0;
            for (StockWatchManager.AlertEntry e : list) {
                if ("CRITICAL".equals(e.severity)) critical++;
                else warning++;
            }
            binding.tvCriticalCount.setText(String.valueOf(critical));
            binding.tvWarningCount.setText(String.valueOf(warning));
            adapter.setItems(list);

            boolean empty = list.isEmpty();
            binding.rvAlerts.setVisibility(empty ? View.GONE : View.VISIBLE);
            binding.emptyAlerts.setVisibility(empty ? View.VISIBLE : View.GONE);
        });
        watchManager.startWatching();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (watchManager != null) watchManager.stopWatching();
        binding = null;
    }

    private static class AlertAdapter extends RecyclerView.Adapter<AlertAdapter.Holder> {
        interface OnRestockListener { void onRestock(StockWatchManager.AlertEntry entry); }
        private final OnRestockListener listener;
        private final boolean canRestock;
        private List<StockWatchManager.AlertEntry> items = new ArrayList<>();

        AlertAdapter(OnRestockListener listener, boolean canRestock) {
            this.listener = listener;
            this.canRestock = canRestock;
        }

        void setItems(List<StockWatchManager.AlertEntry> list) {
            this.items = list != null ? list : new ArrayList<>();
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ItemAlertRowBinding b = ItemAlertRowBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
            return new Holder(b);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            StockWatchManager.AlertEntry e = items.get(position);
            boolean critical = "CRITICAL".equals(e.severity);
            holder.binding.tvAlertTitle.setText(e.itemName != null ? e.itemName : e.itemId);
            holder.binding.tvAlertMessage.setText(e.message);
            holder.binding.alertIconWell.setBackgroundResource(critical ? R.drawable.bg_icon_danger : R.drawable.bg_icon_warning);
            holder.binding.ivAlertIcon.setColorFilter(ContextCompat.getColor(
                    holder.itemView.getContext(), critical ? R.color.caelum_danger : R.color.caelum_warning));
            holder.binding.btnRestock.setVisibility(canRestock ? View.VISIBLE : View.GONE);
            holder.binding.btnRestock.setOnClickListener(v -> listener.onRestock(e));
        }

        @Override
        public int getItemCount() { return items.size(); }

        static class Holder extends RecyclerView.ViewHolder {
            final ItemAlertRowBinding binding;
            Holder(ItemAlertRowBinding binding) {
                super(binding.getRoot());
                this.binding = binding;
            }
        }
    }
}
