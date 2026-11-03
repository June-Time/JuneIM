package com.june.im.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.june.im.common.result.PageResult;
import com.june.im.dto.FriendApplicationDto;
import com.june.im.dto.FriendApplicationHandleDto;
import com.june.im.entity.FriendApplication;
import jakarta.validation.Valid;

public interface FriendApplicationService extends IService<FriendApplication> {

    void apply(@Valid FriendApplicationDto friendApplicationDto);

    PageResult applicationList(int pageNum, int pageSize);

    void handle(@Valid FriendApplicationHandleDto friendApplicationHandleDto);

    void readApplication();
}
