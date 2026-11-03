package com.june.im.controller;

import com.june.im.common.result.PageResult;
import com.june.im.common.result.Result;
import com.june.im.dto.FriendApplicationDto;
import com.june.im.dto.FriendApplicationHandleDto;
import com.june.im.service.FriendApplicationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/friend/apply")
@Tag(name = "好友申请相关接口")
@RequiredArgsConstructor
public class FriendApplicationController {

    private final FriendApplicationService friendApplicationService;

    @PostMapping
    @Operation(summary = "提交好友申请")
    public Result apply(@Valid @RequestBody FriendApplicationDto friendApplicationDto) {
        friendApplicationService.apply(friendApplicationDto);

        return Result.ok();
    }

    @GetMapping("/list")
    @Operation(summary = "分页获取好友申请")
    public Result<PageResult> applicationList(int pageNum, int pageSize) {
        PageResult pageResult = friendApplicationService.applicationList(pageNum, pageSize);

        return Result.ok(pageResult);
    }

    @PostMapping("/handle")
    @Operation(summary = "处理好友申请")
    public Result handle(@RequestBody @Valid FriendApplicationHandleDto friendApplicationHandleDto) {
        friendApplicationService.handle(friendApplicationHandleDto);

        return Result.ok();
    }

    @PostMapping("/read")
    @Operation(summary = "标记好友申请为已读")
    public Result readApplication() {
        friendApplicationService.readApplication();

        return Result.ok();
    }
}
