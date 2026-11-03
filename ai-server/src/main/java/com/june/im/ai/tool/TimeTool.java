package com.june.im.ai.tool;

import com.june.im.ai.tool.time.TimeParser;
import com.june.im.common.context.UserContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(prefix = "ai", name = "enabled", havingValue = "true")
public class TimeTool {

    private static final ZoneOffset OFFSET = ZoneOffset.ofHours(8);
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final TimeParser timeParser;

    @Tool(description = "查询服务端当前东八区时间，直接返回 yyyy-MM-dd HH:mm:ss 格式的字符串。用户询问现在几点或今天几号时使用。")
    public String getCurrentTime() {
        String result = LocalDateTime.now(OFFSET).format(TIME_FORMAT);
        log.info("时间工具执行成功，tool = getCurrentTime, userId = {}", UserContext.getUserId());
        return result;
    }

    @Tool(description = "基于调用时的服务端东八区时间，解析用户的原始日期或时刻，直接返回 Unix 毫秒时间戳。只有日期时取当天零点，时间范围请改为具体日期或时刻，不创建待办或提醒。")
    public long parseTime(
            @ToolParam(description = "用户原始时间表达，例如明天下午三点、两小时后、下周五。只提取时间部分，不提前换算，不补充用户未指定的日期或时段。")
            String expression) {
        long result = timeParser.parse(expression);
        log.info("时间工具执行成功，tool = parseTime, userId = {}", UserContext.getUserId());
        return result;
    }
}
