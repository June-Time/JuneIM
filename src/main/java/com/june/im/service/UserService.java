package com.june.im.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.june.im.common.result.PageResult;
import com.june.im.dto.PasswordDto;
import com.june.im.dto.UserDto;
import com.june.im.entity.User;
import com.june.im.vo.UserVo;

public interface UserService extends IService<User> {

    UserVo getById(Long id);

    void update(UserDto userDto);

    void updatePassword(PasswordDto passwordDto);

    UserVo get();

    UserVo getByUsername(String username);

    PageResult getByName(String name, int pageNum, int pageSize);

}
