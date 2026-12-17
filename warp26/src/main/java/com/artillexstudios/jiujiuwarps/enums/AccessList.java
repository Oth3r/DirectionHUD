package com.artillexstudios.jiujiuwarps.enums;

public enum AccessList {
    WHITELIST("jiujiuwarps_whitelisted", "whitelisted"),
    BLACKLIST("jiujiuwarps_blacklisted", "blacklisted");

    private final String table;
    private final String route;
    AccessList(String table, String route) {
        this.table = table;
        this.route = route;
    }

    public String getTable() {
        return table;
    }

    public String getRoute() {
        return route;
    }
}
