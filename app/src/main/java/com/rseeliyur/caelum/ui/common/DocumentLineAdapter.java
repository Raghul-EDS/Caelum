package com.rseeliyur.caelum.ui.common;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.rseeliyur.caelum.databinding.DocumentLineRowBinding;
import com.rseeliyur.caelum.model.Document;
import com.rseeliyur.caelum.util.FormatUtil;

import java.util.Objects;

public class DocumentLineAdapter extends ListAdapter<Document.DocumentLine, DocumentLineAdapter.LineViewHolder> {

    public interface OnLineActionListener {
        void onQtyChange(String itemId, double delta);
        void onRemove(String itemId);
    }

    private OnLineActionListener listener;

    public DocumentLineAdapter() {
        this(null);
    }

    public DocumentLineAdapter(OnLineActionListener listener) {
        super(new DiffUtil.ItemCallback<Document.DocumentLine>() {
            @Override
            public boolean areItemsTheSame(@NonNull Document.DocumentLine oldItem, @NonNull Document.DocumentLine newItem) {
                return Objects.equals(oldItem.itemId, newItem.itemId);
            }

            @Override
            public boolean areContentsTheSame(@NonNull Document.DocumentLine oldItem, @NonNull Document.DocumentLine newItem) {
                return oldItem.quantity == newItem.quantity
                        && oldItem.unitPrice == newItem.unitPrice
                        && oldItem.lineTotal == newItem.lineTotal
                        && Objects.equals(oldItem.itemName, newItem.itemName);
            }
        });
        this.listener = listener;
    }

    public void setOnLineActionListener(OnLineActionListener listener) {
        this.listener = listener;
    }

    @NonNull
    @Override
    public LineViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        DocumentLineRowBinding binding = DocumentLineRowBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new LineViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull LineViewHolder holder, int position) {
        holder.bind(getItem(position), listener);
    }

    static class LineViewHolder extends RecyclerView.ViewHolder {
        private final DocumentLineRowBinding binding;

        LineViewHolder(DocumentLineRowBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(Document.DocumentLine line, OnLineActionListener listener) {
            binding.textViewItemName.setText(FormatUtil.safe(line.itemName, "Item"));
            binding.textViewDetails.setText(FormatUtil.currency(line.unitPrice) + " / unit");
            binding.tvQtyValue.setText(FormatUtil.qty(line.quantity));
            binding.textViewLineTotal.setText(FormatUtil.currency(line.lineTotal));

            binding.btnQtyPlus.setOnClickListener(v -> {
                if (listener != null) listener.onQtyChange(line.itemId, 1.0);
            });
            binding.btnQtyMinus.setOnClickListener(v -> {
                if (listener != null) listener.onQtyChange(line.itemId, -1.0);
            });
            binding.btnRemoveLine.setOnClickListener(v -> {
                if (listener != null) listener.onRemove(line.itemId);
            });
        }
    }
}
