package com.june.im.controller;

import com.june.im.common.result.PageResult;
import com.june.im.common.result.Result;
import com.june.im.dto.PasswordDto;
import com.june.im.dto.UserDto;
import com.june.im.service.UserService;
import com.june.im.vo.UserVo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/user")
@Tag(name = "用户相关接口")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping
    @Operation(summary = "获取当前用户信息")
    public Result<UserVo> get(){
        UserVo userVo = userService.get();

        return Result.ok(userVo);
    }

    @GetMapping("/username")
    @Operation(summary = "根据用户名查询用户信息")
    public Result<UserVo> getByUsername(@RequestParam String username){
        UserVo userVo = userService.getByUsername(username);

        return Result.ok(userVo);
    }

    @GetMapping("/name")
    @Operation(summary = "根据用户名/名称来模糊查询用户信息")
    public Result<PageResult> getByName(@RequestParam String name, int pageNum, int pageSize){
        PageResult pageResult = userService.getByName(name, pageNum, pageSize);

        return Result.ok(pageResult);
    }

    @GetMapping("/{id}")
    @Operation(summary = "根据用户ID查询用户信息")
    public Result<UserVo> getById(@PathVariable Long id){
        UserVo userVo = userService.getById(id);

        return Result.ok(userVo);
    }

    @PutMapping
    @Operation(summary = "修改当前用户信息")
    public Result update(@RequestBody @Valid UserDto userDto){
        userService.update(userDto);

        return Result.ok();
    }

    @PutMapping("/password")
    @Operation(summary = "修改当前用户密码")
    public Result updatePassword(@RequestBody @Valid PasswordDto passwordDto){
        userService.updatePassword(passwordDto);

        return Result.ok();
    }
}
