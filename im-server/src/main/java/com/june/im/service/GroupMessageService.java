package com.june.im.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.june.im.dto.GroupMessageDto;
import com.june.im.entity.GroupMessage;
import jakarta.validation.Valid;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public interface GroupMessageService extends IService<GroupMessage> {
    void send(@Valid GroupMessageDto groupMessageDto);

    Map<Long, List<GroupMessage>> sendOfflineMessage(LocalDateTime lastTime);

    void read(Long groupId, LocalDateTime lastReadTime);
}
