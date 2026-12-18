package com.xh.bi.framework.security;

public final class PermissionCodes {

    public static final String SYSTEM_ADMIN = "system:admin";
    public static final String SYSTEM_ACCESS_MANAGE = "system:access:manage";
    public static final String SYSTEM_MENU_MANAGE = "system:menu:manage";

    public static final String WORKHOURS_VIEW = "workhours:view";
    public static final String WORKHOURS_EXPORT = "workhours:export";
    public static final String WORKHOURS_NOTIFY = "workhours:notify";

    public static final String HR_VIEW = "hr:view";
    public static final String HR_EXPORT = "hr:export";
    public static final String HR_SALARY_VIEW = "hr:salary:view";
    public static final String HR_SALARY_DETAIL_VIEW = "hr:salary:detail:view";
    public static final String ATTENDANCE_VIEW = "attendance:view";
    public static final String ATTENDANCE_EXPORT = "attendance:export";
    public static final String SALES_VIEW = "sales:view";
    public static final String SALES_EXPORT = "sales:export";
    public static final String ORDER_VIEW = "order:view";
    public static final String ORDER_EXPORT = "order:export";

    private PermissionCodes() {
    }
}
