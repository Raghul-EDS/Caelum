package com.rseeliyur.caelum.util;

import android.util.Log;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.rseeliyur.caelum.model.Document;
import com.rseeliyur.caelum.model.Item;
import com.rseeliyur.caelum.model.Journal;
import com.rseeliyur.caelum.model.Organization;
import com.rseeliyur.caelum.model.PlatformConfig;
import com.rseeliyur.caelum.model.PostingLock;
import com.rseeliyur.caelum.model.Role;
import com.rseeliyur.caelum.model.Stock;
import com.rseeliyur.caelum.model.StockMovement;
import com.rseeliyur.caelum.model.User;
import com.rseeliyur.caelum.model.UserIndex;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Initializes the Firebase Realtime Database schema step-by-step for a newly
 * authenticated Firebase Auth user.
 *
 * Uses separate, rule-friendly writes instead of a single root updateChildren("/")
 * so pre-existing platform/config, platform/super_admins, or user_index entries
 * never cause an atomic "Permission denied at /" failure.
 */
public class DatabaseBootstrapManager {

    private static final String TAG = "DatabaseBootstrap";

    public interface SetupCallback {
        void onSuccess(String orgId, String branchId, String roleType);
        void onError(String message);
    }

    public static class SetupOptions {
        public String uid;
        public String ownerName;
        public String email;
        public String companyName;
        public String currencyCode;
        public String branchName;
        public boolean grantSuperAdmin;
        public boolean seedSampleData;
    }

    public static void initializeWorkspace(SetupOptions options, SetupCallback callback) {
        if (options == null || options.uid == null || options.uid.isEmpty()) {
            callback.onError("Please sign in with Firebase Auth first.");
            return;
        }

        final FirebaseDatabase db = FirebaseUtil.getDatabase();
        final DatabaseReference rootRef = db.getReference();
        final String shortUid = options.uid.substring(0, Math.min(10, options.uid.length()))
                .toLowerCase(Locale.US);
        final String fallbackOrgId = "org_" + shortUid;
        final String mainBranchId = "br_main";
        final String westBranchId = "br_west";
        final String companyName = FormatUtil.safe(options.companyName, "Caelum Demo Enterprise");
        final String currency = FormatUtil.safe(options.currencyCode, "USD").toUpperCase(Locale.US);
        final String branchName = FormatUtil.safe(options.branchName, "Main Branch");
        final String ownerName = FormatUtil.safe(options.ownerName, "Workspace Owner");
        final long now = System.currentTimeMillis();

        // Step 1: Ensure platform/config exists (only write if missing; readable by all)
        rootRef.child(FirebasePaths.PLATFORM_CONFIG).get().addOnCompleteListener(cfgTask -> {
            if (cfgTask.isSuccessful()) {
                DataSnapshot cfgSnap = cfgTask.getResult();
                if (cfgSnap == null || !cfgSnap.exists()) {
                    PlatformConfig config = new PlatformConfig();
                    config.maintenanceMode = false;
                    config.maintenanceMessage = "";
                    config.minSupportedVersionCode = 1;
                    config.latestVersionCode = 1;
                    config.updateUrl = "";
                    config.featureFlags = new HashMap<>();
                    config.featureFlags.put("enableEscPosPrint", true);
                    config.featureFlags.put("enableAnalyticsCharts", true);
                    config.featureFlags.put("allowNewOrgSignup", false);
                    rootRef.child(FirebasePaths.PLATFORM_CONFIG).setValue(config)
                            .addOnFailureListener(e -> Log.w(TAG, "Skipped platform/config write: " + e.getMessage()));
                }
            } else {
                Log.w(TAG, "Could not read platform/config: " + cfgTask.getException());
            }

            // Step 2: Check super_admins (only claim if empty AND user requested Super Admin)
            checkAndClaimSuperAdmin(rootRef, options, isSuperAdmin -> {
                final String roleType = isSuperAdmin ? "SUPER_ADMIN" : "ORG_ADMIN";

                // Step 3: Read or create user_index/<uid>
                DatabaseReference idxRef = rootRef.child(FirebasePaths.USER_INDEX).child(options.uid);
                idxRef.get().addOnCompleteListener(idxTask -> {
                    UserIndex existingIdx = (idxTask.isSuccessful() && idxTask.getResult() != null && idxTask.getResult().exists())
                            ? idxTask.getResult().getValue(UserIndex.class)
                            : null;

                    final String orgId = (existingIdx != null && existingIdx.orgId != null && !existingIdx.orgId.isEmpty())
                            ? existingIdx.orgId
                            : fallbackOrgId;
                    final String branchId = (existingIdx != null && existingIdx.branchId != null && !existingIdx.branchId.isEmpty())
                            ? existingIdx.branchId
                            : mainBranchId;
                    final UserIndex finalIndex = (existingIdx != null && existingIdx.orgId != null)
                            ? existingIdx
                            : new UserIndex(orgId, branchId, roleType);

                    Runnable createOrgRunnable = () -> createOrgWorkspace(
                            rootRef, options, orgId, branchId, westBranchId,
                            companyName, currency, branchName, ownerName,
                            finalIndex, now, callback);

                    if (existingIdx != null && existingIdx.orgId != null) {
                        createOrgRunnable.run();
                    } else {
                        idxRef.setValue(finalIndex).addOnCompleteListener(writeIdxTask -> {
                            if (writeIdxTask.isSuccessful()) {
                                createOrgRunnable.run();
                            } else {
                                String msg = writeIdxTask.getException() != null
                                        ? writeIdxTask.getException().getMessage()
                                        : "Permission denied writing user_index/" + options.uid;
                                callback.onError("Step user_index failed: " + msg);
                            }
                        });
                    }
                });
            });
        });
    }

    private interface BoolCallback {
        void onResult(boolean value);
    }

    private static void checkAndClaimSuperAdmin(DatabaseReference rootRef, SetupOptions options, BoolCallback cb) {
        if (!options.grantSuperAdmin) {
            cb.onResult(false);
            return;
        }
        DatabaseReference saRef = rootRef.child(FirebasePaths.SUPER_ADMINS);
        saRef.get().addOnCompleteListener(task -> {
            if (!task.isSuccessful()) {
                Log.w(TAG, "Could not read super_admins: " + task.getException());
                cb.onResult(false);
                return;
            }
            DataSnapshot snap = task.getResult();
            if (snap != null && snap.child(options.uid).exists()) {
                cb.onResult(true);
                return;
            }
            if (snap == null || !snap.exists()) {
                saRef.child(options.uid).setValue(true).addOnCompleteListener(writeTask -> {
                    if (writeTask.isSuccessful()) {
                        cb.onResult(true);
                    } else {
                        Log.w(TAG, "Could not claim super_admin: " + writeTask.getException());
                        cb.onResult(false);
                    }
                });
            } else {
                // Another super_admin already exists — still allow Org Admin workspace setup
                Log.i(TAG, "super_admins already initialized; continuing as ORG_ADMIN");
                cb.onResult(false);
            }
        });
    }

    private static void createOrgWorkspace(DatabaseReference rootRef, SetupOptions options,
                                           String orgId, String mainBranchId, String westBranchId,
                                           String companyName, String currency, String branchName,
                                           String ownerName, UserIndex finalIndex, long now,
                                           SetupCallback callback) {
        // Prepare full org node object so a single write at orgs/<orgId> passes !data.exists()
        Map<String, Object> orgData = new HashMap<>();

        Organization.Meta meta = new Organization.Meta();
        meta.name = companyName;
        meta.legalName = companyName + " LLC";
        meta.currency = currency;
        meta.email = options.email;
        meta.status = "ACTIVE";
        meta.plan = "Enterprise";
        meta.createdAt = now;
        orgData.put("meta", meta);

        Map<String, Object> branches = new HashMap<>();
        Organization.Branch mainBranch = new Organization.Branch();
        mainBranch.branchId = mainBranchId;
        mainBranch.name = branchName;
        mainBranch.code = "BR-001";
        mainBranch.active = true;
        branches.put(mainBranchId, mainBranch);

        if (options.seedSampleData) {
            Organization.Branch westBranch = new Organization.Branch();
            westBranch.branchId = westBranchId;
            westBranch.name = "Westside Retail";
            westBranch.code = "BR-002";
            westBranch.active = true;
            branches.put(westBranchId, westBranch);
        }
        orgData.put("branches", branches);

        Role adminRole = makeRole("admin", "Administrator", "Full access to all modules",
                true, true, true, true, true, true, true, true, true);
        Map<String, Object> roles = new HashMap<>();
        roles.put("admin", adminRole);
        roles.put("manager", makeRole("manager", "Branch Manager", "Operations, inventory, sales & reports",
                true, true, true, true, true, false, true, true, true));
        roles.put("sales", makeRole("sales", "Sales Associate", "Create invoices & print receipts",
                false, false, true, false, false, false, true, false, true));
        roles.put("inventory", makeRole("inventory", "Inventory Clerk", "Stock counts, purchases & catalog",
                true, true, false, true, false, false, true, false, false));
        orgData.put("roles", roles);

        User owner = new User(options.uid, ownerName, options.email, null, orgId, "admin", null, true);
        Map<String, Object> users = new HashMap<>();
        users.put(options.uid, owner);
        orgData.put("users", users);

        if (options.seedSampleData) {
            populateSampleOrgData(orgData, mainBranchId, westBranchId, options.uid, now);
        }

        // Write orgs/<orgId> with setValue on initial creation so !data.exists() cascades cleanly to every child
        DatabaseReference orgRef = rootRef.child(FirebasePaths.getOrgPath(orgId));
        orgRef.setValue(orgData).addOnCompleteListener(orgTask -> {
            if (orgTask.isSuccessful()) {
                SessionManager sm = SessionManager.getInstance();
                sm.setUserIndex(finalIndex);
                sm.setCurrentUser(owner);
                sm.setCurrentRole(adminRole);
                sm.setOrgMeta(companyName, currency);
                sm.setSelectedBranch(mainBranchId, branchName);
                callback.onSuccess(orgId, mainBranchId, finalIndex.roleType);
            } else {
                // If org already existed and user wasn't admin yet, try writing only the owner's profile
                String errMsg = orgTask.getException() != null
                        ? orgTask.getException().getMessage()
                        : "Permission denied at orgs/" + orgId;
                callback.onError("Step orgs/" + orgId + " failed: " + errMsg
                        + "\nUID: " + options.uid);
            }
        });
    }

    private static Role makeRole(String id, String name, String desc,
                                 boolean masters, boolean purchase, boolean sales,
                                 boolean inventory, boolean finance, boolean users,
                                 boolean post, boolean canVoid, boolean print) {
        Role r = new Role(id, name, desc);
        r.canManageMasters = masters;
        r.canManagePurchase = purchase;
        r.canManageSales = sales;
        r.canManageInventory = inventory;
        r.canManageFinance = finance;
        r.canManageUsers = users;
        r.canPost = post;
        r.canVoid = canVoid;
        r.canPrint = print;
        return r;
    }

    private static void populateSampleOrgData(Map<String, Object> orgData,
                                              String mainBranch, String westBranch,
                                              String uid, long now) {
        List<Item> items = Arrays.asList(
                new Item("itm_scanner", "SKU-1001", "8901001001", "Wireless Barcode Scanner", "Hardware", null, "Pcs", 8, 52.0, 89.0, 0.05, true),
                new Item("itm_printer", "SKU-1002", "8901001002", "Bluetooth Label Printer", "Hardware", null, "Pcs", 5, 118.0, 199.0, 0.05, true),
                new Item("itm_rolls", "SKU-2001", "8901002001", "Thermal Receipt Roll 80mm", "Supplies", null, "Pack", 12, 14.0, 24.5, 0.05, true),
                new Item("itm_drawer", "SKU-1003", "8901001003", "Heavy-Duty Cash Drawer", "Hardware", null, "Pcs", 4, 65.0, 115.0, 0.05, true),
                new Item("itm_stand", "SKU-3001", "8901003001", "Aluminum Tablet POS Stand", "Accessories", null, "Pcs", 6, 28.0, 49.0, 0.05, true),
                new Item("itm_labels", "SKU-2002", "8901002002", "Shipping Labels (500/Roll)", "Supplies", null, "Roll", 10, 9.5, 18.0, 0.05, true)
        );

        double[] mainQty = {24, 0, 5, 14, 18, 3};
        double[] westQty = {12, 6, 20, 7, 10, 15};

        Map<String, Object> itemsMap = new HashMap<>();
        Map<String, Object> mainStock = new HashMap<>();
        Map<String, Object> westStock = new HashMap<>();

        for (int i = 0; i < items.size(); i++) {
            Item item = items.get(i);
            itemsMap.put(item.itemId, item);
            mainStock.put(item.itemId, new Stock(mainQty[i], item.purchasePrice, 0, now, "SEED"));
            westStock.put(item.itemId, new Stock(westQty[i], item.purchasePrice, 0, now, "SEED"));
        }

        Map<String, Object> stockMap = new HashMap<>();
        stockMap.put(mainBranch, mainStock);
        stockMap.put(westBranch, westStock);

        Map<String, Object> salesDocs = new HashMap<>();
        Map<String, Object> purchaseDocs = new HashMap<>();
        Map<String, Object> journals = new HashMap<>();
        Map<String, Object> movements = new HashMap<>();
        Map<String, Object> postings = new HashMap<>();

        long day = 86_400_000L;
        String[] customers = {"Acme Retail Group", "Metro Mart", "Northside Pharmacy", "Vertex Coffee Co", "Walk-in Customer"};
        double[] saleTotals = {890.0, 1240.5, 645.0, 1520.0, 980.0};
        double[] purchaseTotals = {620.0, 480.0, 950.0, 410.0, 560.0};

        for (int i = 0; i < 5; i++) {
            long ts = now - ((4 - i) * day) - (i * 3_600_000L);
            Item refItem = items.get(i % items.size());

            // Sample Sale
            String sId = "SEED-SALE-" + (i + 1);
            Document sale = new Document();
            sale.docId = sId;
            sale.type = "SALE";
            sale.date = ts;
            sale.partnerId = customers[i];
            sale.status = "POSTED";
            sale.postingId = "POST-" + sId;
            sale.totalAmount = saleTotals[i];
            Document.DocumentLine sl = new Document.DocumentLine();
            sl.itemId = refItem.itemId;
            sl.itemName = refItem.name;
            sl.quantity = Math.max(1, Math.round(saleTotals[i] / Math.max(1.0, refItem.salePrice)));
            sl.unitPrice = refItem.salePrice;
            sl.lineTotal = saleTotals[i];
            sale.lines = new ArrayList<>();
            sale.lines.add(sl);
            salesDocs.put(sId, sale);

            List<Journal.JournalLine> sLines = new ArrayList<>();
            sLines.add(new Journal.JournalLine("11000", saleTotals[i], 0));
            sLines.add(new Journal.JournalLine("41000", 0, saleTotals[i]));
            journals.put("JRN-" + sId, new Journal("JRN-" + sId, ts, "SALE", sId, "SALE · " + customers[i], sLines));
            movements.put("MOVE-" + sId, new StockMovement("MOVE-" + sId, refItem.itemId, "SALE", -sl.quantity, refItem.purchasePrice, ts, sId));
            postings.put(sale.postingId, new PostingLock("SALE", sId, ts, uid));

            // Sample Purchase
            String pId = "SEED-PUR-" + (i + 1);
            Document pur = new Document();
            pur.docId = pId;
            pur.type = "PURCHASE";
            pur.date = ts - 1_800_000L;
            pur.partnerId = "Global Supply Co";
            pur.status = "POSTED";
            pur.postingId = "POST-" + pId;
            pur.totalAmount = purchaseTotals[i];
            Document.DocumentLine pl = new Document.DocumentLine();
            pl.itemId = refItem.itemId;
            pl.itemName = refItem.name;
            pl.quantity = Math.max(1, Math.round(purchaseTotals[i] / Math.max(1.0, refItem.purchasePrice)));
            pl.unitPrice = refItem.purchasePrice;
            pl.lineTotal = purchaseTotals[i];
            pur.lines = new ArrayList<>();
            pur.lines.add(pl);
            purchaseDocs.put(pId, pur);

            List<Journal.JournalLine> pLines = new ArrayList<>();
            pLines.add(new Journal.JournalLine("12000", purchaseTotals[i], 0));
            pLines.add(new Journal.JournalLine("21000", 0, purchaseTotals[i]));
            journals.put("JRN-" + pId, new Journal("JRN-" + pId, ts - 1_800_000L, "PURCHASE", pId, "PURCHASE · Global Supply Co", pLines));
            movements.put("MOVE-" + pId, new StockMovement("MOVE-" + pId, refItem.itemId, "PURCHASE", pl.quantity, refItem.purchasePrice, ts - 1_800_000L, pId));
            postings.put(pur.postingId, new PostingLock("PURCHASE", pId, ts - 1_800_000L, uid));
        }

        Map<String, Object> mainDocs = new HashMap<>();
        mainDocs.put("sales", salesDocs);
        mainDocs.put("purchases", purchaseDocs);
        Map<String, Object> documents = new HashMap<>();
        documents.put(mainBranch, mainDocs);

        Map<String, Object> mainLedger = new HashMap<>();
        mainLedger.put("journals", journals);
        mainLedger.put("stock_movements", movements);
        Map<String, Object> ledger = new HashMap<>();
        ledger.put(mainBranch, mainLedger);

        orgData.put("items", itemsMap);
        orgData.put("stock", stockMap);
        orgData.put("documents", documents);
        orgData.put("ledger", ledger);
        orgData.put("postings", postings);
    }
}
