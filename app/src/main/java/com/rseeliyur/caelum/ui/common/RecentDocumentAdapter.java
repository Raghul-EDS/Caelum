package com.rseeliyur.caelum.ui.common;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.rseeliyur.caelum.R;
import com.rseeliyur.caelum.databinding.ItemRecentDocBinding;
import com.rseeliyur.caelum.model.Document;
import com.rseeliyur.caelum.util.FormatUtil;

import java.util.Objects;

public class RecentDocumentAdapter extends ListAdapter<Document, RecentDocumentAdapter.DocViewHolder> {

    public interface OnDocumentClickListener {
        void onDocumentClick(Document doc);
    }

    private final OnDocumentClickListener listener;

    public RecentDocumentAdapter(OnDocumentClickListener listener) {
        super(new DiffUtil.ItemCallback<Document>() {
            @Override
            public boolean areItemsTheSame(@NonNull Document oldItem, @NonNull Document newItem) {
                return Objects.equals(oldItem.docId, newItem.docId);
            }

            @Override
            public boolean areContentsTheSame(@NonNull Document oldItem, @NonNull Document newItem) {
                return Objects.equals(oldItem.status, newItem.status)
                        && Objects.equals(oldItem.partnerId, newItem.partnerId)
                        && oldItem.totalAmount == newItem.totalAmount
                        && oldItem.date == newItem.date;
            }
        });
        this.listener = listener;
    }

    @NonNull
    @Override
    public DocViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemRecentDocBinding binding = ItemRecentDocBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new DocViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull DocViewHolder holder, int position) {
        Document doc = getItem(position);
        holder.bind(doc);
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onDocumentClick(doc);
        });
    }

    static class DocViewHolder extends RecyclerView.ViewHolder {
        private final ItemRecentDocBinding binding;

        DocViewHolder(ItemRecentDocBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(Document doc) {
            Context ctx = itemView.getContext();
            boolean isPurchase = "PURCHASE".equals(doc.type);
            int lineCount = doc.lines != null ? doc.lines.size() : 0;

            binding.tvDocPartner.setText(FormatUtil.safe(doc.partnerId, isPurchase ? "Supplier" : "Customer"));
            binding.tvDocMeta.setText(String.format("%s · #%s · %d items · %s",
                    isPurchase ? "PURCHASE" : "SALE",
                    FormatUtil.shortId(doc.docId),
                    lineCount,
                    FormatUtil.relativeTime(doc.date)));
            binding.tvDocAmount.setText(FormatUtil.currency(doc.totalAmount));

            if (isPurchase) {
                binding.iconWell.setBackgroundResource(R.drawable.bg_icon_violet);
                binding.ivDocType.setImageResource(R.drawable.ic_purchase);
                binding.ivDocType.setColorFilter(ContextCompat.getColor(ctx, R.color.caelum_violet));
            } else {
                binding.iconWell.setBackgroundResource(R.drawable.bg_icon_info);
                binding.ivDocType.setImageResource(R.drawable.ic_sales);
                binding.ivDocType.setColorFilter(ContextCompat.getColor(ctx, R.color.caelum_info));
            }

            String status = FormatUtil.safe(doc.status, "DRAFT");
            binding.tvDocStatus.setText(status);
            if ("VOIDED".equals(status) || "VOID".equals(status)) {
                binding.tvDocStatus.setBackgroundResource(R.drawable.bg_badge_danger);
                binding.tvDocStatus.setTextColor(ContextCompat.getColor(ctx, R.color.caelum_on_danger_container));
            } else if ("POSTED".equals(status)) {
                binding.tvDocStatus.setBackgroundResource(R.drawable.bg_badge_success);
                binding.tvDocStatus.setTextColor(ContextCompat.getColor(ctx, R.color.caelum_on_success_container));
            } else {
                binding.tvDocStatus.setBackgroundResource(R.drawable.bg_badge_warning);
                binding.tvDocStatus.setTextColor(ContextCompat.getColor(ctx, R.color.caelum_on_warning_container));
            }
        }
    }
}
