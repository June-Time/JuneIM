package com.june.im.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.june.im.dto.GroupMessageDto;
import com.june.im.dto.GroupMessageReadDto;
import com.june.im.dto.GroupMessageSyncDto;
import com.june.im.entity.GroupMessage;
import com.june.im.vo.GroupMessageStateVo;
import com.june.im.vo.GroupMessageVo;
import com.june.im.vo.MessageSyncVo;

public interface GroupMessageService extends IService<GroupMessage> {
    GroupMessage send(GroupMessageDto groupMessageDto);

    MessageSyncVo<GroupMessageVo> sync(GroupMessageSyncDto dto);

    GroupMessageStateVo read(GroupMessageReadDto dto);

    GroupMessageStateVo state(Long groupId);
}
