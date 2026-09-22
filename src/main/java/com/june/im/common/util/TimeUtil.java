package com.june.im.common.util;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public class TimeUtil {

    private static final DateTimeFormatter DATE_STAMP_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd");

    private TimeUtil() {
    }

    public static String getCurrentDateStamp() {
        return LocalDate.now(ZoneId.systemDefault()).format(DATE_STAMP_FORMATTER);
    }
}
