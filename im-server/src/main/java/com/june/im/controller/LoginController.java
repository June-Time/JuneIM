package com.june.im.controller;

import com.june.im.common.result.Result;
import com.june.im.dto.LoginDto;
import com.june.im.dto.RefreshDto;
import com.june.im.dto.RegisterDto;
import com.june.im.service.LoginService;
import com.june.im.vo.LoginVo;
import com.june.im.vo.RefreshVo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "登录相关接口")
@RequiredArgsConstructor
public class LoginController {

    private final LoginService loginService;

    @PostMapping("/login")
    @Operation(summary = "用户登录")
    public Result<LoginVo> login(@RequestBody @Valid LoginDto loginDto){
        LoginVo loginVo = loginService.login(loginDto);

        return Result.ok(loginVo);
    }

    @PostMapping("/register")
    @Operation(summary = "用户注册")
    public Result register(@RequestBody @Valid RegisterDto registerDto){
        LoginVo loginVo = loginService.register(registerDto);

        return Result.ok(loginVo);
    }

    @PostMapping("/logout")
    @Operation(summary = "退出登录")
    public Result logout(){
        loginService.logout();

        return Result.ok();
    }

    @PostMapping("/refresh")
    @Operation(summary = "刷新访问令牌")
    public Result<RefreshVo> refresh(@RequestBody @Valid RefreshDto refreshDto){
        RefreshVo refreshVo = loginService.refresh(refreshDto);

        return Result.ok(refreshVo);
    }
}
