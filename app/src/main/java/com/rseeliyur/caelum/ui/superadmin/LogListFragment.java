package com.rseeliyur.caelum.ui.superadmin;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.rseeliyur.caelum.R;
import com.rseeliyur.caelum.databinding.FragmentLogListBinding;
import com.rseeliyur.caelum.databinding.ItemLogRowBinding;
import com.rseeliyur.caelum.model.AppLog;
import com.rseeliyur.caelum.util.FirebasePaths;
import com.rseeliyur.caelum.util.FirebaseUtil;
import com.rseeliyur.caelum.util.FormatUtil;
import com.rseeliyur.caelum.util.AccessControl;
import com.rseeliyur.caelum.util.Logger;
import com.rseeliyur.caelum.util.SessionManager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class LogListFragment extends Fragment {

    private FragmentLogListBinding binding;
    private LogAdapter adapter;
    private DatabaseReference logsRef;
    private ValueEventListener logsListener;
    private final List<AppLog> allLogs = new ArrayList<>();
    private final List<AppLog> remoteLogs = new ArrayList<>();
    private final List<AppLog> localLogs = new ArrayList<>();
    private String filterLevel = "ALL";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentLogListBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (!(getActivity() instanceof SuperAdminActivity)
                && AccessControl.redirectIfDenied(this, R.id.logListFragment)) return;

        adapter = new LogAdapter(this::showLogDetails);
        binding.rvLogs.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvLogs.setAdapter(adapter);
        Logger.syncPendingLogs();

        SessionManager sm = SessionManager.getInstance();
        String orgId = sm.getOrgId();
        
        // If we are in SuperAdminActivity, we might want platform logs.
        // If we are in MainActivity, we want Org logs.
        if (getActivity() instanceof SuperAdminActivity) {
            logsRef = FirebaseUtil.getDatabase().getReference(FirebasePaths.PLATFORM_LOGS);
        } else if (orgId != null) {
            logsRef = FirebaseUtil.getDatabase().getReference(FirebasePaths.getOrgLogsPath(orgId));
        }

        binding.chipGroupLogLevel.setOnCheckedStateChangeListener((group, checkedIds) -> {
            int id = checkedIds.isEmpty() ? R.id.chip_all_logs : checkedIds.get(0);
            if (id == R.id.chip_errors) filterLevel = "ERROR";
            else if (id == R.id.chip_crashes) filterLevel = "CRASH";
            else if (id == R.id.chip_cases) filterLevel = "CASE";
            else filterLevel = "ALL";
            applyFilters();
        });

        binding.btnExportLogs.setOnClickListener(v -> exportLogs());

        if (logsRef != null) {
            loadLogs();
        }
        loadLocalLogs(orgId);
    }

    private void loadLogs() {
        logsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (binding == null) return;
                remoteLogs.clear();
                for (DataSnapshot ds : snapshot.getChildren()) {
                    AppLog log = ds.getValue(AppLog.class);
                    if (log != null) {
                        remoteLogs.add(log);
                    }
                }
                mergeAndApplyFilters();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (getContext() != null) {
                    Toast.makeText(getContext(), "Failed to load logs: " + error.getMessage(), Toast.LENGTH_SHORT).show();
                }
            }
        };
        logsRef.limitToLast(300).addValueEventListener(logsListener);
    }

    private void loadLocalLogs(String orgId) {
        boolean isSuperAdmin = getActivity() instanceof SuperAdminActivity;
        Logger.getLocalLogs(logs -> {
            if (binding == null) return;
            localLogs.clear();
            for (AppLog log : logs) {
                if (isSuperAdmin || (orgId != null && orgId.equals(log.orgId))) {
                    localLogs.add(log);
                }
            }
            mergeAndApplyFilters();
        });
    }

    private void mergeAndApplyFilters() {
        Map<String, AppLog> logsById = new LinkedHashMap<>();
        for (AppLog log : remoteLogs) logsById.put(log.logId, log);
        for (AppLog log : localLogs) logsById.put(log.logId, log);
        allLogs.clear();
        allLogs.addAll(logsById.values());
        Collections.sort(allLogs, (a, b) -> Long.compare(b.timestamp, a.timestamp));
        applyFilters();
    }

    private void applyFilters() {
        if (binding == null || adapter == null) return;
        List<AppLog> filtered = new ArrayList<>();
        for (AppLog log : allLogs) {
            if ("ALL".equals(filterLevel) || filterLevel.equals(log.level)) {
                filtered.add(log);
            }
        }
        adapter.setLogs(filtered);
        binding.emptyLogs.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
        binding.rvLogs.setVisibility(filtered.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void showLogDetails(AppLog log) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(log.level + " @ " + log.tag)
                .setMessage("Time: " + FormatUtil.dateTime(log.timestamp) +
                        "\nUser: " + log.userName + " (" + log.userId + ")" +
                        "\nDevice: " + log.deviceModel + " (OS " + log.osVersion + ")" +
                        "\nDevice ID: " + log.deviceId +
                        "\nApp version: " + log.appVersion +
                        "\nOrganization: " + log.orgId + " / Branch: " + log.branchId +
                        "\nMessage: " + log.message +
                        (log.stackTrace != null ? "\n\nStack Trace:\n" + log.stackTrace : ""))
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.copy_stack_trace, (d, w) -> {
                    if (log.stackTrace != null) {
                        android.content.ClipboardManager clipboard = (android.content.ClipboardManager) requireContext().getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                        android.content.ClipData clip = android.content.ClipData.newPlainText("Caelum Stack Trace", log.stackTrace);
                        clipboard.setPrimaryClip(clip);
                        Toast.makeText(getContext(), R.string.stack_trace_copied, Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    private void exportLogs() {
        if (allLogs.isEmpty()) {
            Toast.makeText(getContext(), R.string.no_logs_to_export, Toast.LENGTH_SHORT).show();
            return;
        }

        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        String json = gson.toJson(allLogs);

        try {
            File cachePath = new File(requireContext().getCacheDir(), "logs");
            if (!cachePath.exists() && !cachePath.mkdirs()) {
                throw new IOException("Unable to create log export directory");
            }
            File logFile = new File(cachePath, "caelum_debug_logs_" + System.currentTimeMillis() + ".json");
            try (FileOutputStream stream = new FileOutputStream(logFile)) {
                stream.write(json.getBytes(StandardCharsets.UTF_8));
            }

            Uri contentUri = FileProvider.getUriForFile(requireContext(), "com.rseeliyur.caelum.fileprovider", logFile);

            if (contentUri != null) {
                Intent shareIntent = new Intent();
                shareIntent.setAction(Intent.ACTION_SEND);
                shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                shareIntent.setDataAndType(contentUri, "application/json");
                shareIntent.putExtra(Intent.EXTRA_STREAM, contentUri);
                startActivity(Intent.createChooser(shareIntent, getString(R.string.share_logs_title)));
            }
        } catch (IOException e) {
            Toast.makeText(getContext(), getString(R.string.export_failed, e.getMessage()), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (logsRef != null && logsListener != null) logsRef.removeEventListener(logsListener);
        binding = null;
    }

    private static class LogAdapter extends RecyclerView.Adapter<LogAdapter.Holder> {
        interface OnLogClickListener { void onLogClick(AppLog log); }
        private final OnLogClickListener listener;
        private List<AppLog> items = new ArrayList<>();

        LogAdapter(OnLogClickListener listener) {
            this.listener = listener;
        }

        void setLogs(List<AppLog> logs) {
            this.items = logs;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ItemLogRowBinding b = ItemLogRowBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
            return new Holder(b);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            AppLog log = items.get(position);
            String level = log.level != null ? log.level : "INFO";
            holder.binding.tvLogLevel.setText(level);
            holder.binding.tvLogTag.setText(log.tag != null ? log.tag : "App");
            holder.binding.tvLogTime.setText(FormatUtil.time(log.timestamp));
            holder.binding.tvLogMessage.setText(log.message != null ? log.message : "No details available");
            holder.binding.tvLogUser.setText(log.userName != null ? log.userName : "Unknown user");
            String deviceModel = log.deviceModel != null ? log.deviceModel : "Unknown device";
            String osVersion = log.osVersion != null ? log.osVersion : "unknown";
            String deviceId = log.deviceId != null ? log.deviceId : "legacy device";
            holder.binding.tvLogDevice.setText(deviceModel + " (OS " + osVersion + ") - " + deviceId);

            int color;
            switch (level) {
                case "CRASH": color = R.color.caelum_danger; break;
                case "ERROR": color = R.color.caelum_warning; break;
                case "CASE": color = R.color.md_theme_primary; break;
                case "INFO": color = R.color.caelum_success; break;
                default: color = R.color.md_theme_primary; break;
            }
            holder.binding.tvLogLevel.setBackgroundTintList(ContextCompat.getColorStateList(holder.itemView.getContext(), color));
            
            holder.binding.tvViewStack.setVisibility(log.stackTrace != null ? View.VISIBLE : View.GONE);
            holder.itemView.setOnClickListener(v -> listener.onLogClick(log));
        }

        @Override
        public int getItemCount() { return items.size(); }

        static class Holder extends RecyclerView.ViewHolder {
            final ItemLogRowBinding binding;
            Holder(ItemLogRowBinding binding) {
                super(binding.getRoot());
                this.binding = binding;
            }
        }
    }
}
