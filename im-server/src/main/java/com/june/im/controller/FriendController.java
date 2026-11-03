package com.june.im.controller;

import com.june.im.common.result.PageResult;
import com.june.im.common.result.Result;
import com.june.im.service.FriendService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/friend")
@Tag(name = "好友相关接口")
@RequiredArgsConstructor
public class FriendController {

    private final FriendService friendService;

    @GetMapping("/list")
    @Operation(summary = "分页获取好友列表")
    public Result<PageResult> list(int pageNum, int pageSize) {
        PageResult pageResult = friendService.list(pageNum, pageSize);

        return Result.ok(pageResult);
    }

    @PostMapping("/{friendId}")
    @Operation(summary = "删除好友")
    public Result delete(@PathVariable Long friendId){
        friendService.delete(friendId);

        return Result.ok();
    }

    @GetMapping("/isFriend/{friendId}")
    @Operation(summary = "判断是否是好友")
    public Result isFriend(@RequestParam Long userId, @PathVariable Long friendId){
        boolean flag = friendService.isFriend(userId, friendId);

        return Result.ok(flag);
    }
}
