package com.june.im.service;

import com.june.im.dto.LoginDto;
import com.june.im.dto.RefreshDto;
import com.june.im.dto.RegisterDto;
import com.june.im.vo.LoginVo;
import com.june.im.vo.RefreshVo;
import jakarta.validation.Valid;

public interface LoginService {
    LoginVo login(LoginDto loginDto);

    LoginVo register(RegisterDto registerDto);

    void logout();

    RefreshVo refresh(@Valid RefreshDto refreshDto);
}
