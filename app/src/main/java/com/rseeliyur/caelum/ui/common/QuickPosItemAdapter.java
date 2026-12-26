package com.rseeliyur.caelum.ui.common;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.rseeliyur.caelum.databinding.ItemQuickPosTileBinding;
import com.rseeliyur.caelum.model.Item;
import com.rseeliyur.caelum.util.FormatUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * Horizontal one-tap product tile strip for ultra-fast Sales & Purchase POS entry.
 */
public class QuickPosItemAdapter extends RecyclerView.Adapter<QuickPosItemAdapter.TileHolder> {

    public interface OnQuickAddListener {
        void onQuickAdd(Item item);
    }

    private final boolean usePurchasePrice;
    private final OnQuickAddListener listener;
    private List<Item> items = new ArrayList<>();

    public QuickPosItemAdapter(boolean usePurchasePrice, OnQuickAddListener listener) {
        this.usePurchasePrice = usePurchasePrice;
        this.listener = listener;
    }

    public void setItems(List<Item> list) {
        this.items = list != null ? list : new ArrayList<>();
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public TileHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemQuickPosTileBinding b = ItemQuickPosTileBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new TileHolder(b);
    }

    @Override
    public void onBindViewHolder(@NonNull TileHolder holder, int position) {
        Item item = items.get(position);
        holder.binding.tvQuickName.setText(FormatUtil.safe(item.name, "Item"));
        double price = usePurchasePrice ? item.purchasePrice : item.salePrice;
        holder.binding.tvQuickPrice.setText(FormatUtil.currency(price));
        holder.itemView.setOnClickListener(v -> {
            v.animate().cancel();
            v.setScaleX(0.96f);
            v.setScaleY(0.96f);
            v.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
            if (listener != null) listener.onQuickAdd(item);
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class TileHolder extends RecyclerView.ViewHolder {
        final ItemQuickPosTileBinding binding;

        TileHolder(ItemQuickPosTileBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
