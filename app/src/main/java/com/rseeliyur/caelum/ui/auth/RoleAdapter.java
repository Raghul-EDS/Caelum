package com.rseeliyur.caelum.ui.auth;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.rseeliyur.caelum.databinding.ItemRoleRowBinding;
import com.rseeliyur.caelum.model.Role;

import java.util.ArrayList;
import java.util.List;

public class RoleAdapter extends RecyclerView.Adapter<RoleAdapter.RoleViewHolder> {

    private List<Role> roles = new ArrayList<>();
    private OnRoleClickListener listener;

    public interface OnRoleClickListener {
        void onRoleClick(Role role);
    }

    public RoleAdapter(OnRoleClickListener listener) {
        this.listener = listener;
    }

    public void setRoles(List<Role> roles) {
        this.roles = roles;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public RoleViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemRoleRowBinding binding = ItemRoleRowBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
        return new RoleViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull RoleViewHolder holder, int position) {
        holder.bind(roles.get(position));
    }

    @Override
    public int getItemCount() {
        return roles.size();
    }

    class RoleViewHolder extends RecyclerView.ViewHolder {
        private final ItemRoleRowBinding binding;

        public RoleViewHolder(ItemRoleRowBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        public void bind(Role role) {
            binding.tvRoleName.setText(role.name);
            binding.tvRoleDescription.setText(role.description);
            itemView.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onRoleClick(role);
                }
            });
        }
    }
}
