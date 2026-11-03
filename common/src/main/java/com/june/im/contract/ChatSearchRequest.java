package com.june.im.contract;

public record ChatSearchRequest(Long targetId, String keyword, String startTime, String endTime, Integer limit) {
}
