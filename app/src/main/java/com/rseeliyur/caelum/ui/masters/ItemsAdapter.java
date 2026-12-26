package com.rseeliyur.caelum.ui.masters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.rseeliyur.caelum.R;
import com.rseeliyur.caelum.databinding.ItemRowBinding;
import com.rseeliyur.caelum.model.Item;
import com.rseeliyur.caelum.model.Stock;
import com.rseeliyur.caelum.util.FormatUtil;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public class ItemsAdapter extends ListAdapter<Item, ItemsAdapter.ItemViewHolder> {

    public interface OnItemClickListener {
        void onItemClick(Item item);
    }

    private final OnItemClickListener listener;
    private Map<String, Stock> stockMap = new HashMap<>();

    public ItemsAdapter() {
        this(null);
    }

    public ItemsAdapter(OnItemClickListener listener) {
        super(new DiffUtil.ItemCallback<Item>() {
            @Override
            public boolean areItemsTheSame(@NonNull Item oldItem, @NonNull Item newItem) {
                return Objects.equals(oldItem.itemId, newItem.itemId);
            }

            @Override
            public boolean areContentsTheSame(@NonNull Item oldItem, @NonNull Item newItem) {
                return Objects.equals(oldItem.name, newItem.name)
                        && Objects.equals(oldItem.sku, newItem.sku)
                        && Objects.equals(oldItem.category, newItem.category)
                        && Objects.equals(oldItem.unit, newItem.unit)
                        && oldItem.salePrice == newItem.salePrice
                        && oldItem.purchasePrice == newItem.purchasePrice
                        && oldItem.reorderLevel == newItem.reorderLevel
                        && oldItem.active == newItem.active
                        && Objects.equals(oldItem.imageUrl, newItem.imageUrl);
            }
        });
        this.listener = listener;
    }

    public void setStockMap(Map<String, Stock> map) {
        this.stockMap = map != null ? map : new HashMap<>();
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ItemViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemRowBinding binding = ItemRowBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
        return new ItemViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ItemViewHolder holder, int position) {
        Item item = getItem(position);
        Stock stock = item.itemId != null ? stockMap.get(item.itemId) : null;
        holder.bind(item, stock);
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onItemClick(item);
            }
        });
    }

    static class ItemViewHolder extends RecyclerView.ViewHolder {
        private final ItemRowBinding binding;

        ItemViewHolder(ItemRowBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(Item item, Stock stock) {
            Context ctx = itemView.getContext();
            binding.textViewItemName.setText(FormatUtil.safe(item.name, "Unnamed Item"));
            binding.textViewSku.setText("SKU: " + FormatUtil.safe(item.sku, "—"));
            binding.textViewPrice.setText(FormatUtil.currency(item.salePrice));
            binding.chipCategory.setText(FormatUtil.safe(item.category, "General"));

            double marginPct = item.salePrice > 0
                    ? ((item.salePrice - item.purchasePrice) / item.salePrice) * 100.0 : 0.0;
            binding.tvMarginBadge.setText(String.format(Locale.getDefault(), "%.0f%% margin", marginPct));

            double qty = stock != null ? stock.qtyOnHand : 0.0;
            String unit = FormatUtil.safe(item.unit, "pcs");

            if (!item.active) {
                binding.textViewStock.setText("Inactive");
                binding.textViewStock.setBackgroundResource(R.drawable.bg_badge_danger);
                binding.textViewStock.setTextColor(ContextCompat.getColor(ctx, R.color.caelum_on_danger_container));
            } else if (qty <= 0) {
                binding.textViewStock.setText("Out · 0 " + unit);
                binding.textViewStock.setBackgroundResource(R.drawable.bg_badge_danger);
                binding.textViewStock.setTextColor(ContextCompat.getColor(ctx, R.color.caelum_on_danger_container));
            } else if (qty <= item.reorderLevel) {
                binding.textViewStock.setText("Low · " + FormatUtil.qty(qty) + " " + unit);
                binding.textViewStock.setBackgroundResource(R.drawable.bg_badge_warning);
                binding.textViewStock.setTextColor(ContextCompat.getColor(ctx, R.color.caelum_on_warning_container));
            } else {
                binding.textViewStock.setText(FormatUtil.qty(qty) + " " + unit);
                binding.textViewStock.setBackgroundResource(R.drawable.bg_badge_success);
                binding.textViewStock.setTextColor(ContextCompat.getColor(ctx, R.color.caelum_on_success_container));
            }

            if (item.imageUrl != null && !item.imageUrl.trim().isEmpty()) {
                binding.ivItemPhoto.setPadding(0, 0, 0, 0);
                binding.ivItemPhoto.setScaleType(ImageView.ScaleType.CENTER_CROP);
                binding.ivItemPhoto.clearColorFilter();
                Glide.with(ctx)
                        .load(item.imageUrl)
                        .placeholder(R.drawable.ic_inventory)
                        .transform(new RoundedCorners(20))
                        .into(binding.ivItemPhoto);
            } else {
                int pad = (int) (12 * ctx.getResources().getDisplayMetrics().density);
                binding.ivItemPhoto.setPadding(pad, pad, pad, pad);
                binding.ivItemPhoto.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                binding.ivItemPhoto.setImageResource(R.drawable.ic_inventory);
                binding.ivItemPhoto.setColorFilter(ContextCompat.getColor(ctx, R.color.caelum_text_muted));
            }
        }
    }
}
