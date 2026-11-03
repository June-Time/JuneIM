package com.june.im.controller;

import com.june.im.common.result.PageResult;
import com.june.im.common.result.Result;
import com.june.im.dto.GroupMemberDeleteDto;
import com.june.im.dto.GroupMemberDto;
import com.june.im.dto.query.GroupMemberQuery;
import com.june.im.service.GroupMemberService;
import com.june.im.vo.GroupVo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/group/member")
@Tag(name = "群成员相关接口")
@RequiredArgsConstructor
public class GroupMemberController {

    private final GroupMemberService groupMemberService;

    @PostMapping
    @Operation(summary = "添加群成员")
    public Result add(@RequestBody @Valid GroupMemberDto groupMemberDto){
        groupMemberService.insert(groupMemberDto);

        return Result.ok();
    }

    @GetMapping("/list")
    @Operation(summary = "分页获取群成员")
    public Result<PageResult> list(@RequestBody @Valid GroupMemberQuery groupMemberQuery){
        PageResult pageResult = groupMemberService.list(groupMemberQuery);

        return Result.ok(pageResult);
    }

    @DeleteMapping("/{groupId}")
    @Operation(summary = "退出群聊")
    public Result quit(@PathVariable Long groupId){
        groupMemberService.delete(groupId);

        return Result.ok();
    }

    @DeleteMapping()
    @Operation(summary = "群主踢出群成员")
    public Result kick(@RequestBody @Valid GroupMemberDeleteDto groupMemberDeleteDto){
        groupMemberService.deleteByOwner(groupMemberDeleteDto);

        return Result.ok();
    }

    @GetMapping("/list/group")
    @Operation(summary = "查询用户加入的群聊列表")
    public Result<PageResult> listByUserId(int pageNum, int pageSize){
        PageResult pageResult = groupMemberService.listByUserId(pageNum, pageSize);

        return Result.ok(pageResult);
    }
}
