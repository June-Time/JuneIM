package com.june.im.ai.tool.time;

import com.june.im.common.exception.BizException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 无状态的本地时间解析器，每次调用以当前东八区时间为基准。
 * 直接返回 Unix 毫秒时间戳，仅日期按当天零点计算。
 * 只匹配完整时间表达，不从业务句子中猜测或截取日期。
 */
@Component
@ConditionalOnProperty(prefix = "ai", name = "enabled", havingValue = "true")
public class TimeParser {

    private static final ZoneOffset OFFSET = ZoneOffset.ofHours(8);
    private static final String NUMBER = "[0-9零〇一二两三四五六七八九十百千万]+";
    private static final Pattern ARABIC_NUMBER = Pattern.compile("[0-9]+");
    private static final Pattern NUMERIC_DATE = Pattern.compile("(\\d{4})([-/])(\\d{1,2})\\2(\\d{1,2})");
    private static final Pattern CHINESE_DATE = Pattern.compile("(?:(\\d{4})年)?(" + NUMBER + ")月(" + NUMBER + ")[日号]");
    private static final Pattern MONTH_DAY = Pattern.compile("(本月|这个月|上个月|下个月)(" + NUMBER + ")[日号]");
    private static final Pattern WEEKDAY = Pattern.compile("(上|本|这|下)?(?:周|星期)([一二三四五六日天1-7])");
    private static final Pattern DATE_OFFSET = Pattern.compile("(" + NUMBER + ")(?:个)?(天|周|星期)(前|后)");
    private static final Pattern DURATION_OFFSET = Pattern.compile("(" + NUMBER + "|半)(?:个)?(秒钟?|分钟|小时)(前|后)");
    private static final Pattern DATE_RANGE = Pattern.compile("(?:从)?(.+?)(?:到|至)(.+)");
    private static final Pattern TIME_SUFFIX = Pattern.compile("(.*?)(上午|下午|晚上|今晚)?"
            + "(\\d+:\\d+(?::\\d+)?|" + NUMBER + "(?:点|时)(?:半|" + NUMBER + "分?(?:" + NUMBER + "秒)?)?)");
    private static final Pattern CHINESE_TIME = Pattern.compile("(" + NUMBER + ")(?:点|时)(?:(半)|(" + NUMBER + ")分?(?:(" + NUMBER + ")秒)?)?");
    private static final Pattern PERIOD_ONLY = Pattern.compile("(.*?)(上午|下午|晚上|今晚)");
    private static final Map<String, Integer> RELATIVE_DAYS = Map.of(
            "前天", -2, "昨天", -1, "今天", 0, "明天", 1, "后天", 2);
    private static final Set<String> PERIOD_RANGES = Set.of(
            "上周", "本周", "这周", "下周", "上个月", "本月", "这个月", "下个月");

    public long parse(String expression) {
        if (expression == null || expression.isBlank()) {
            throw new BizException("请提供需要解析的时间表达");
        }
        // 保留数字日期与时刻之间的分隔，避免将日期末尾和小时连成一个数字。
        String text = expression.strip().replace('：', ':')
                .replaceAll("(?<=\\d)\\s+(?=\\d+:)", "T")
                .replaceAll("\\s+", "");
        try {
            OffsetDateTime referenceTime = OffsetDateTime.now(OFFSET).truncatedTo(ChronoUnit.SECONDS);
            return parseExpression(text, referenceTime);
        } catch (DateTimeException | NumberFormatException | ArithmeticException exception) {
            throw new BizException("日期、时间或数字不合法，请检查后重试");
        }
    }

    private long parseExpression(String text, OffsetDateTime referenceTime) {
        LocalDate today = referenceTime.toLocalDate();

        if (DATE_RANGE.matcher(text).matches() || PERIOD_RANGES.contains(text)) {
            throw new BizException("时间范围无法转换为单个时间戳，请指定具体日期或时刻");
        }

        Matcher durationMatcher = DURATION_OFFSET.matcher(text);
        if (durationMatcher.matches()) {
            String number = durationMatcher.group(1);
            String unit = durationMatcher.group(2);
            if ("半".equals(number) && !"小时".equals(unit)) {
                throw unsupported();
            }
            long seconds = "半".equals(number) ? 1800 : Math.multiplyExact(parseNumber(number), switch (unit) {
                case "小时" -> 3600;
                case "分钟" -> 60;
                default -> 1;
            });
            if ("前".equals(durationMatcher.group(3))) {
                seconds = -seconds;
            }
            return referenceTime.plusSeconds(seconds).toInstant().toEpochMilli();
        }

        LocalDate date = parseDate(text, today);
        if (date != null) {
            return date.atStartOfDay().toInstant(OFFSET).toEpochMilli();
        }

        Matcher timeMatcher = TIME_SUFFIX.matcher(text);
        if (timeMatcher.matches()) {
            String dateText = timeMatcher.group(1).replaceFirst("[的T]$", "");
            String period = timeMatcher.group(2);
            LocalDate datePart = dateText.isEmpty() ? today : parseDate(dateText, today);
            if (datePart == null) {
                throw unsupported();
            }
            if ("今晚".equals(period) && !dateText.isEmpty() && !"今天".equals(dateText)) {
                throw new BizException("指定日期与今晚的含义不一致，请明确日期和时刻");
            }
            LocalTime time = parseTime(timeMatcher.group(3), period);
            return datePart.atTime(time).toInstant(OFFSET).toEpochMilli();
        }

        Matcher periodMatcher = PERIOD_ONLY.matcher(text);
        if (periodMatcher.matches()) {
            String dateText = periodMatcher.group(1).replaceFirst("的$", "");
            if (dateText.isEmpty() || parseDate(dateText, today) != null) {
                throw new BizException("仅指定了时段，请补充具体几点几分");
            }
        }
        throw unsupported();
    }

    private LocalDate parseDate(String text, LocalDate today) {
        Integer relativeDays = RELATIVE_DAYS.get(text);
        if (relativeDays != null) {
            return today.plusDays(relativeDays);
        }

        Matcher matcher = NUMERIC_DATE.matcher(text);
        if (matcher.matches()) {
            return LocalDate.of(Integer.parseInt(matcher.group(1)),
                    Integer.parseInt(matcher.group(3)), Integer.parseInt(matcher.group(4)));
        }
        matcher = CHINESE_DATE.matcher(text);
        if (matcher.matches()) {
            boolean hasYear = matcher.group(1) != null;
            int year = hasYear ? Integer.parseInt(matcher.group(1)) : today.getYear();
            return LocalDate.of(year, Math.toIntExact(parseNumber(matcher.group(2))),
                    Math.toIntExact(parseNumber(matcher.group(3))));
        }
        matcher = MONTH_DAY.matcher(text);
        if (matcher.matches()) {
            YearMonth month = YearMonth.from(today).plusMonths(monthOffset(matcher.group(1)));
            return month.atDay(Math.toIntExact(parseNumber(matcher.group(2))));
        }
        matcher = WEEKDAY.matcher(text);
        if (matcher.matches()) {
            long weeks = switch (matcher.group(1) == null ? "本" : matcher.group(1)) {
                case "上" -> -1;
                case "下" -> 1;
                default -> 0;
            };
            String dayText = matcher.group(2);
            int day = "日".equals(dayText) || "天".equals(dayText) ? 7 : Math.toIntExact(parseNumber(dayText));
            LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            return monday.plusWeeks(weeks).plusDays(day - 1);
        }
        matcher = DATE_OFFSET.matcher(text);
        if (matcher.matches()) {
            long days = parseNumber(matcher.group(1));
            if (!"天".equals(matcher.group(2))) {
                days = Math.multiplyExact(days, 7);
            }
            if ("前".equals(matcher.group(3))) {
                days = -days;
            }
            return today.plusDays(days);
        }
        return null;
    }

    private int monthOffset(String text) {
        return switch (text) {
            case "上个月" -> -1;
            case "下个月" -> 1;
            default -> 0;
        };
    }

    private LocalTime parseTime(String text, String period) {
        int hour;
        int minute = 0;
        int second = 0;
        boolean colonTime = text.contains(":");
        if (colonTime) {
            String[] fields = text.split(":");
            hour = Integer.parseInt(fields[0]);
            minute = Integer.parseInt(fields[1]);
            if (fields.length == 3) {
                second = Integer.parseInt(fields[2]);
            }
        } else {
            Matcher matcher = CHINESE_TIME.matcher(text);
            if (!matcher.matches()) {
                throw new BizException("请明确具体几点几分");
            }
            hour = Math.toIntExact(parseNumber(matcher.group(1)));
            if (matcher.group(2) != null) {
                minute = 30;
            } else if (matcher.group(3) != null) {
                minute = Math.toIntExact(parseNumber(matcher.group(3)));
                if (matcher.group(4) != null) {
                    second = Math.toIntExact(parseNumber(matcher.group(4)));
                }
            }
        }

        // 先检查实际取值范围，再区分时段缺失和相互矛盾的表达。
        LocalTime.of(hour, minute, second);
        if (period == null) {
            if (!colonTime && hour >= 1 && hour <= 12) {
                throw new BizException("请补充上午、下午或晚上，或使用明确的24小时制时刻");
            }
        } else {
            boolean validPeriod = switch (period) {
                case "上午" -> hour <= 11;
                case "下午" -> hour >= 1 && hour <= 12;
                case "晚上", "今晚" -> hour >= 6 && hour <= 11;
                default -> false;
            };
            if (!validPeriod) {
                throw new BizException("时段与小时含义不明确，请补充明确日期和24小时制时刻");
            }
            if (!"上午".equals(period) && hour < 12) {
                hour += 12;
            }
        }
        return LocalTime.of(hour, minute, second);
    }

    private long parseNumber(String text) {
        if (ARABIC_NUMBER.matcher(text).matches()) {
            return Long.parseLong(text);
        }
        long total = 0;
        long section = 0;
        int digit = -1;
        int previousUnit = 10000;
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            int nextDigit = switch (character) {
                case '零', '〇' -> 0;
                case '一' -> 1;
                case '二', '两' -> 2;
                case '三' -> 3;
                case '四' -> 4;
                case '五' -> 5;
                case '六' -> 6;
                case '七' -> 7;
                case '八' -> 8;
                case '九' -> 9;
                default -> -1;
            };
            if (nextDigit >= 0) {
                if (digit > 0) {
                    throw new NumberFormatException("中文数字格式不合法");
                }
                digit = nextDigit;
                continue;
            }
            int unit = switch (character) {
                case '十' -> 10;
                case '百' -> 100;
                case '千' -> 1000;
                case '万' -> 10000;
                default -> throw new NumberFormatException("中文数字格式不合法");
            };
            if (unit == 10000) {
                if (total != 0 || section == 0 && digit <= 0) {
                    throw new NumberFormatException("中文数字格式不合法");
                }
                total = Math.multiplyExact(section + Math.max(digit, 0), unit);
                section = 0;
                digit = -1;
                previousUnit = 10000;
            } else {
                if (unit >= previousUnit || digit <= 0 && !(unit == 10 && index == 0)) {
                    throw new NumberFormatException("中文数字格式不合法");
                }
                section += (digit < 0 ? 1 : digit) * unit;
                previousUnit = unit;
                digit = -1;
            }
        }
        return Math.addExact(total, section + Math.max(digit, 0));
    }

    private BizException unsupported() {
        return new BizException("暂不支持该时间表达，请提供明确的公历日期、时刻或常用相对时间");
    }
}
