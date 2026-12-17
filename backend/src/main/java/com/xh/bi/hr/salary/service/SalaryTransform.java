package com.xh.bi.hr.salary.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

public final class SalaryTransform {

    public static final String OTHER = "其他";
    public static final String POSITION_IDL = "IDL";
    public static final String POSITION_DL = "DL";
    public static final String SALARY_HOURLY = "时薪";
    public static final String SALARY_MONTHLY = "月薪";
    public static final String EMPLOYMENT_FORMAL = "正式";
    public static final String EMPLOYMENT_DISPATCH = "派遣";
    public static final String LOCATION_DONGGUAN = "东莞";
    public static final String LOCATION_SHENZHEN = "深圳";
    public static final List<String> SENIORITY_ORDER = List.of(
        "一年以下", "1-2年", "3-4年", "5-10年", "10年以上", OTHER);
    public static final List<String> EDUCATION_ORDER = List.of(
        "博士", "硕士", "本科", "大专", "中专及以下", OTHER);

    private static final Set<String> FORMAL_TOKENS =
        Set.of("办公室人员", "普工", "后勤", "技师", "领班", "保安");
    private static final List<String> SECONDARY_OR_BELOW_TOKENS =
        List.of("小学", "初中", "高中", "高一", "高二", "高三", "中专", "职高", "职中", "中技");

    private SalaryTransform() {
    }

    public static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public static String transformName(String billName, String infoName) {
        String bill = trimToNull(billName);
        if (bill != null) {
            return bill;
        }
        String info = trimToNull(infoName);
        return info != null ? info : "";
    }

    public static String transformPositionType(String raw) {
        String value = trimToNull(raw);
        if (POSITION_IDL.equalsIgnoreCase(value)) {
            return POSITION_IDL;
        }
        if (POSITION_DL.equalsIgnoreCase(value)) {
            return POSITION_DL;
        }
        return OTHER;
    }

    public static String transformSalaryType(String raw) {
        String value = trimToNull(raw);
        if ("1".equals(value) || "计时".equals(value)) {
            return SALARY_HOURLY;
        }
        if ("2".equals(value)) {
            return SALARY_MONTHLY;
        }
        return OTHER;
    }

    public static String transformSeniorityBand(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return OTHER;
        }
        BigDecimal years;
        try {
            years = new BigDecimal(value);
        } catch (NumberFormatException e) {
            return OTHER;
        }
        if (years.signum() < 0) {
            return OTHER;
        }
        if (years.compareTo(BigDecimal.ONE) < 0) {
            return "一年以下";
        }
        if (years.compareTo(BigDecimal.valueOf(3)) < 0) {
            return "1-2年";
        }
        if (years.compareTo(BigDecimal.valueOf(5)) < 0) {
            return "3-4年";
        }
        if (years.compareTo(BigDecimal.TEN) < 0) {
            return "5-10年";
        }
        return "10年以上";
    }

    public static String transformEducation(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return OTHER;
        }
        if (value.contains("博士")) {
            return "博士";
        }
        if (value.contains("硕士")) {
            return "硕士";
        }
        if (value.contains("专升本") || value.contains("本科")) {
            return "本科";
        }
        if (value.contains("专科") || value.contains("大专")) {
            return "大专";
        }
        for (String token : SECONDARY_OR_BELOW_TOKENS) {
            if (value.contains(token)) {
                return "中专及以下";
            }
        }
        return OTHER;
    }

    public static String transformEmploymentType(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return EMPLOYMENT_FORMAL;
        }
        for (String token : FORMAL_TOKENS) {
            if (value.contains(token)) {
                return EMPLOYMENT_FORMAL;
            }
        }
        return EMPLOYMENT_DISPATCH;
    }

    public static String transformLocation(String raw) {
        return raw != null && raw.contains(LOCATION_DONGGUAN) ? LOCATION_DONGGUAN : LOCATION_SHENZHEN;
    }

    public static String transformDepartment(String raw) {
        String value = trimToNull(raw);
        return value != null ? value : OTHER;
    }

    public static String transformJobLevel(String raw) {
        String value = trimToNull(raw);
        return value != null ? value : OTHER;
    }

    public static String transformEmploymentStatus(String raw) {
        String value = trimToNull(raw);
        return "在职".equals(value) ? "在职" : "离职";
    }

    public static int compareJobLevel(String left, String right) {
        return compareJobLevel(left, right, false);
    }

    public static int compareEducation(String left, String right) {
        return Integer.compare(
            orderIndex(EDUCATION_ORDER, left),
            orderIndex(EDUCATION_ORDER, right));
    }

    private static int orderIndex(List<String> order, String value) {
        int index = order.indexOf(value);
        return index < 0 ? order.size() : index;
    }

    public static int compareJobLevelDesc(String left, String right) {
        return compareJobLevel(left, right, true);
    }

    private static int compareJobLevel(String left, String right, boolean descending) {
        boolean leftOther = OTHER.equals(left);
        boolean rightOther = OTHER.equals(right);
        if (leftOther || rightOther) {
            if (leftOther && rightOther) {
                return 0;
            }
            return leftOther ? 1 : -1;
        }
        BigDecimal leftNumber = parseNumber(left);
        BigDecimal rightNumber = parseNumber(right);
        if (leftNumber != null && rightNumber != null) {
            int compared = descending
                ? rightNumber.compareTo(leftNumber)
                : leftNumber.compareTo(rightNumber);
            if (compared != 0) {
                return compared;
            }
        } else if (leftNumber != null) {
            return -1;
        } else if (rightNumber != null) {
            return 1;
        }
        return descending ? right.compareTo(left) : left.compareTo(right);
    }

    private static BigDecimal parseNumber(String value) {
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
