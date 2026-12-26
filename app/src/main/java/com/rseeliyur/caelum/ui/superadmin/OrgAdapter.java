package com.rseeliyur.caelum.ui.superadmin;

import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.rseeliyur.caelum.R;
import com.rseeliyur.caelum.databinding.ItemOrgRowBinding;
import com.rseeliyur.caelum.model.Organization;
import com.rseeliyur.caelum.util.FormatUtil;

import java.util.ArrayList;
import java.util.List;

public class OrgAdapter extends RecyclerView.Adapter<OrgAdapter.OrgViewHolder> {

    private List<Organization> orgs = new ArrayList<>();

    public void setOrgs(List<Organization> orgs) {
        this.orgs = orgs != null ? orgs : new ArrayList<>();
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public OrgViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemOrgRowBinding binding = ItemOrgRowBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new OrgViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull OrgViewHolder holder, int position) {
        holder.bind(orgs.get(position));
    }

    @Override
    public int getItemCount() {
        return orgs.size();
    }

    static class OrgViewHolder extends RecyclerView.ViewHolder {
        private final ItemOrgRowBinding binding;

        OrgViewHolder(ItemOrgRowBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(Organization org) {
            if (org.meta != null) {
                binding.tvOrgName.setText(FormatUtil.safe(org.meta.name, "Org " + org.orgId));
                binding.tvOrgDetails.setText("Plan: " + FormatUtil.safe(org.meta.plan, "Standard")
                        + " · " + FormatUtil.safe(org.meta.legalName, org.orgId));
                String status = FormatUtil.safe(org.meta.status, "ACTIVE");
                binding.chipStatus.setText(status);

                if ("SUSPENDED".equalsIgnoreCase(status) || "TRIAL_EXPIRED".equalsIgnoreCase(status)) {
                    binding.chipStatus.setBackgroundResource(R.drawable.bg_badge_danger);
                    binding.chipStatus.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.caelum_on_danger_container));
                } else {
                    binding.chipStatus.setBackgroundResource(R.drawable.bg_badge_success);
                    binding.chipStatus.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.caelum_on_success_container));
                }

                if (org.meta.logoUrl != null && !org.meta.logoUrl.isEmpty()) {
                    binding.ivOrgLogo.setPadding(0, 0, 0, 0);
                    binding.ivOrgLogo.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    binding.ivOrgLogo.clearColorFilter();
                    Glide.with(itemView.getContext())
                            .load(org.meta.logoUrl)
                            .circleCrop()
                            .into(binding.ivOrgLogo);
                }
            } else {
                binding.tvOrgName.setText("Org #" + FormatUtil.shortId(org.orgId));
                binding.tvOrgDetails.setText("Pending setup");
                binding.chipStatus.setText("NEW");
            }
        }
    }
}
