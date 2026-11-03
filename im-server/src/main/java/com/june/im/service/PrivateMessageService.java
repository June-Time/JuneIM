package com.june.im.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.june.im.dto.PrivateMessageDto;
import com.june.im.entity.PrivateMessage;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public interface PrivateMessageService extends IService<PrivateMessage> {
    void send(PrivateMessageDto privateMessageDto);

    Map<Long, List<PrivateMessage>> sendOfflineMessage(LocalDateTime lastTime);

    void read(Long friendId);

}
