package com.rainan.ledger.common;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

/**
 * 财务计算统一入口：金额固定 2 位小数、HALF_UP，禁止依赖数据库 DECIMAL 的浮点行为。
 */
public final class LedgerMath {

    public static final int SCALE = 2;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final Pattern MONTH_PATTERN = Pattern.compile("^\\d{4}-(0[1-9]|1[0-2])$");

    private LedgerMath() {
    }

    public static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(SCALE);
    }

    public static BigDecimal money(BigDecimal value) {
        return value == null ? zero() : value.setScale(SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal divide(BigDecimal dividend, BigDecimal divisor) {
        if (dividend == null || divisor == null || divisor.signum() == 0) {
            return zero();
        }
        return dividend.divide(divisor, SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal divide(BigDecimal dividend, long divisor) {
        return divide(dividend, BigDecimal.valueOf(divisor));
    }

    /**
     * part 占 total 的百分比，保留 2 位小数；total 为 0 时返回 0.00。
     */
    public static BigDecimal percent(BigDecimal part, BigDecimal total) {
        if (part == null || total == null || total.signum() == 0) {
            return zero();
        }
        return part.multiply(HUNDRED).divide(total, SCALE, RoundingMode.HALF_UP);
    }

    public static YearMonth parseMonth(String month) {
        if (month == null || month.isBlank()) {
            throw new BusinessException(400, "月份参数不能为空，格式：YYYY-MM");
        }
        String trimmed = month.trim();
        if (!MONTH_PATTERN.matcher(trimmed).matches()) {
            throw new BusinessException(400, "月份格式错误，应为 YYYY-MM");
        }
        try {
            return YearMonth.parse(trimmed);
        } catch (DateTimeParseException e) {
            throw new BusinessException(400, "月份格式错误，应为 YYYY-MM");
        }
    }
}
