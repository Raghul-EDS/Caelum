package com.rseeliyur.caelum.ui.auth;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.firebase.database.DatabaseReference;
import com.rseeliyur.caelum.R;
import com.rseeliyur.caelum.databinding.ItemUserRowBinding;
import com.rseeliyur.caelum.model.User;
import com.rseeliyur.caelum.util.FormatUtil;

import java.util.ArrayList;
import java.util.List;

public class UserAdapter extends RecyclerView.Adapter<UserAdapter.UserViewHolder> {

    private List<User> users = new ArrayList<>();
    private final DatabaseReference usersRef;
    private final OnUserClickListener listener;
    private OnUserQrClickListener qrListener;
    private OnUserRemoveListener removeListener;

    public interface OnUserClickListener {
        void onUserClick(User user);
    }

    public interface OnUserQrClickListener {
        void onQrClick(User user);
    }

    public interface OnUserRemoveListener {
        void onRemove(User user);
    }

    public UserAdapter(DatabaseReference usersRef, OnUserClickListener listener) {
        this(usersRef, listener, null, null);
    }

    public UserAdapter(DatabaseReference usersRef, OnUserClickListener listener, OnUserQrClickListener qrListener) {
        this(usersRef, listener, qrListener, null);
    }

    public UserAdapter(DatabaseReference usersRef, OnUserClickListener listener,
                       OnUserQrClickListener qrListener, OnUserRemoveListener removeListener) {
        this.usersRef = usersRef;
        this.listener = listener;
        this.qrListener = qrListener;
        this.removeListener = removeListener;
    }

    public void setUsers(List<User> users) {
        this.users = users != null ? users : new ArrayList<>();
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public UserViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemUserRowBinding binding = ItemUserRowBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new UserViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull UserViewHolder holder, int position) {
        holder.bind(users.get(position));
    }

    @Override
    public int getItemCount() {
        return users.size();
    }

    class UserViewHolder extends RecyclerView.ViewHolder {
        private final ItemUserRowBinding binding;

        UserViewHolder(ItemUserRowBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(User user) {
            binding.tvUserName.setText(FormatUtil.safe(user.name, "Team Member"));
            String branchText = user.branchId != null ? user.branchId : itemView.getContext().getString(R.string.all_branches);
            String roleText = FormatUtil.safe(user.roleId, "member");
            String shiftSuffix = user.shiftOnly ? " · OTP" : "";
            binding.tvUserRoleBranch.setText(itemView.getContext().getString(R.string.user_role_branch_format, roleText, branchText) + shiftSuffix);

            binding.switchUserActive.setOnCheckedChangeListener(null);
            binding.switchUserActive.setChecked(user.active);
            binding.switchUserActive.setOnCheckedChangeListener((button, isActive) -> {
                if (user.uid != null) {
                    user.active = isActive;
                    usersRef.child(user.uid).child("active").setValue(isActive);
                }
            });

            binding.btnUserQr.setOnClickListener(v -> {
                if (qrListener != null) qrListener.onQrClick(user);
            });
            binding.btnRemoveUser.setOnClickListener(v -> {
                if (removeListener != null) removeListener.onRemove(user);
            });
            binding.btnRemoveUser.setVisibility(removeListener != null ? View.VISIBLE : View.GONE);

            if (user.photoUrl != null && !user.photoUrl.isEmpty()) {
                binding.ivUserPhoto.setPadding(0, 0, 0, 0);
                binding.ivUserPhoto.setScaleType(ImageView.ScaleType.CENTER_CROP);
                binding.ivUserPhoto.clearColorFilter();
                Glide.with(itemView.getContext())
                        .load(user.photoUrl)
                        .circleCrop()
                        .into(binding.ivUserPhoto);
            } else {
                int pad = (int) (10 * itemView.getContext().getResources().getDisplayMetrics().density);
                binding.ivUserPhoto.setPadding(pad, pad, pad, pad);
                binding.ivUserPhoto.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                binding.ivUserPhoto.setImageResource(R.drawable.ic_person);
                binding.ivUserPhoto.setColorFilter(ContextCompat.getColor(itemView.getContext(), R.color.caelum_info));
            }

            itemView.setOnClickListener(v -> {
                if (listener != null) listener.onUserClick(user);
            });
        }
    }
}
