package com.rseeliyur.caelum.ui.org;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.database.DatabaseReference;
import com.rseeliyur.caelum.databinding.ItemBranchRowBinding;
import com.rseeliyur.caelum.model.Organization;
import com.rseeliyur.caelum.util.FormatUtil;

import java.util.ArrayList;
import java.util.List;

public class BranchAdapter extends RecyclerView.Adapter<BranchAdapter.BranchViewHolder> {

    private List<Organization.Branch> branches = new ArrayList<>();
    private final DatabaseReference branchesRef;

    public BranchAdapter(DatabaseReference branchesRef) {
        this.branchesRef = branchesRef;
    }

    public void setBranches(List<Organization.Branch> branches) {
        this.branches = branches != null ? branches : new ArrayList<>();
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public BranchViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemBranchRowBinding binding = ItemBranchRowBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new BranchViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull BranchViewHolder holder, int position) {
        holder.bind(branches.get(position));
    }

    @Override
    public int getItemCount() {
        return branches.size();
    }

    class BranchViewHolder extends RecyclerView.ViewHolder {
        private final ItemBranchRowBinding binding;

        BranchViewHolder(ItemBranchRowBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(Organization.Branch branch) {
            binding.tvBranchName.setText(FormatUtil.safe(branch.name, "Branch"));
            binding.tvBranchCode.setText("Code: " + FormatUtil.safe(branch.code, branch.branchId));

            // Clear previous listener before updating checked state to prevent phantom Firebase writes on recycle
            binding.switchActive.setOnCheckedChangeListener(null);
            binding.switchActive.setChecked(branch.active);
            binding.switchActive.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (branch.branchId != null) {
                    branch.active = isChecked;
                    branchesRef.child(branch.branchId).child("active").setValue(isChecked);
                }
            });
        }
    }
}
