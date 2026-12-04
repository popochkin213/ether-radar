package com.ether.radar.core;

import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.telephony.CellInfo;
import android.telephony.CellInfoCdma;
import android.telephony.CellInfoGsm;
import android.telephony.CellInfoLte;
import android.telephony.CellInfoNr;
import android.telephony.CellInfoWcdma;
import android.telephony.TelephonyManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Соты вокруг: без подключения, только данные модема. */
public final class CellScanner {

    public interface Callback {
        void onCells(List<CellTower> cells);
    }

    private final Context context;
    private final TelephonyManager telephony;
    private final Callback callback;
    private final Handler main = new Handler(Looper.getMainLooper());
    private String lastError;

    public CellScanner(Context context, Callback callback) {
        this.context = context.getApplicationContext();
        this.callback = callback;
        this.telephony = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
    }

    public void scan() {
        if (telephony == null) return;
        try {
            List<CellInfo> all = telephony.getAllCellInfo();
            if (all == null) {
                callback.onCells(Collections.emptyList());
                return;
            }
            String networkName;
            String simName;
            String mccMnc;
            try {
                networkName = telephony.getNetworkOperatorName();
                simName = telephony.getSimOperatorName();
                mccMnc = telephony.getNetworkOperator();
                if (mccMnc == null || mccMnc.isEmpty()) mccMnc = telephony.getSimOperator();
            } catch (Exception e) {
                networkName = "";
                simName = "";
                mccMnc = "";
            }
            String operator = OperatorNames.resolve(mccMnc, networkName, simName);
            String code = OperatorNames.code(mccMnc);

            Map<String, CellTower> map = new LinkedHashMap<>();
            for (CellInfo info : all) {
                try {
                    CellTower tower = parse(info, operator, code);
                    if (tower == null) continue;
                    CellTower old = map.get(tower.id);
                    if (old == null || tower.dbm > old.dbm) map.put(tower.id, tower);
                } catch (Exception ignored) {
                }
            }
            List<CellTower> out = new ArrayList<>(map.values());
            Collections.sort(out, new Comparator<CellTower>() {
                @Override
                public int compare(CellTower a, CellTower b) {
                    return Integer.compare(b.dbm, a.dbm);
                }
            });
            if (out.size() > 16) out = new ArrayList<>(out.subList(0, 16));
            callback.onCells(out);
            lastError = null;
        } catch (SecurityException e) {
            error("Геолокация нужна для данных о сотах");
        } catch (Exception e) {
            error("Модем не отдал данные о сотах");
        }
    }

    private CellTower parse(CellInfo info, String operator, String mccMnc) {
        if (info instanceof CellInfoLte) {
            CellInfoLte lte = (CellInfoLte) info;
            int ci = lte.getCellIdentity().getCi();
            int pci = lte.getCellIdentity().getPci();
            int dbm = lte.getCellSignalStrength().getDbm();
            return new CellTower("LTE-" + ci + "-" + pci, "LTE", operator, mccMnc, dbm);
        }
        if (info instanceof CellInfoWcdma) {
            CellInfoWcdma w = (CellInfoWcdma) info;
            int cid = w.getCellIdentity().getCid();
            int psc = w.getCellIdentity().getPsc();
            int dbm = w.getCellSignalStrength().getDbm();
            return new CellTower("3G-" + cid + "-" + psc, "3G", operator, mccMnc, dbm);
        }
        if (info instanceof CellInfoGsm) {
            CellInfoGsm g = (CellInfoGsm) info;
            int cid = g.getCellIdentity().getCid();
            int lac = g.getCellIdentity().getLac();
            int dbm = g.getCellSignalStrength().getDbm();
            return new CellTower("GSM-" + lac + "-" + cid, "GSM", operator, mccMnc, dbm);
        }
        if (info instanceof CellInfoCdma) {
            CellInfoCdma c = (CellInfoCdma) info;
            int bid = c.getCellIdentity().getBasestationId();
            int nid = c.getCellIdentity().getNetworkId();
            int dbm = c.getCellSignalStrength().getDbm();
            return new CellTower("CDMA-" + nid + "-" + bid, "CDMA", operator, mccMnc, dbm);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && info instanceof CellInfoNr) {
            CellInfoNr nr = (CellInfoNr) info;
            android.telephony.CellIdentityNr id = (android.telephony.CellIdentityNr) nr.getCellIdentity();
            long nci = id.getNci();
            int pci = id.getPci();
            int dbm = nr.getCellSignalStrength().getDbm();
            return new CellTower("NR-" + nci + "-" + pci, "5G NR", operator, mccMnc, dbm);
        }
        return null;
    }

    private void error(String message) {
        if (message.equals(lastError)) return;
        lastError = message;
        main.post(() -> callback.onCells(Collections.emptyList()));
    }
}
