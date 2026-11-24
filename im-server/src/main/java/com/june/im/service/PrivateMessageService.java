package com.june.im.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.june.im.dto.PrivateMessageDto;
import com.june.im.dto.PrivateMessageReadDto;
import com.june.im.dto.PrivateMessageSyncDto;
import com.june.im.entity.PrivateMessage;
import com.june.im.vo.MessageSyncVo;
import com.june.im.vo.PrivateMessageStateVo;
import com.june.im.vo.PrivateMessageVo;

public interface PrivateMessageService extends IService<PrivateMessage> {
    PrivateMessage send(PrivateMessageDto privateMessageDto);

    MessageSyncVo<PrivateMessageVo> sync(PrivateMessageSyncDto dto);

    PrivateMessageStateVo read(PrivateMessageReadDto dto);

    PrivateMessageStateVo state(Long friendId);

}
