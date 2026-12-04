package com.ether.radar.core;

/** Сота сотовой связи, которую видит модем. */
public final class CellTower {
    public final String id;
    public final String type;
    public final String operator;
    public final String mccMnc;
    public final int dbm;

    public CellTower(String id, String type, String operator, int dbm) {
        this(id, type, operator, "", dbm);
    }

    public CellTower(String id, String type, String operator, String mccMnc, int dbm) {
        this.id = id;
        this.type = type;
        this.operator = operator;
        this.mccMnc = mccMnc == null ? "" : mccMnc;
        this.dbm = dbm;
    }
}
