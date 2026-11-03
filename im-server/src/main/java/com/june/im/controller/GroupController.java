package com.june.im.controller;

import com.june.im.common.result.PageResult;
import com.june.im.common.result.Result;
import com.june.im.dto.GroupDto;
import com.june.im.dto.GroupUpdateDto;
import com.june.im.service.GroupService;
import com.june.im.vo.GroupVo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/group")
@Tag(name = "群聊相关接口")
@RequiredArgsConstructor
public class GroupController {

    private final GroupService groupService;

    @PostMapping()
    @Operation(summary = "创建群聊")
    public Result create(@RequestBody @Valid GroupDto groupDto){
        groupService.insert(groupDto);

        return Result.ok();
    }

    @GetMapping("/{groupId}")
    @Operation(summary = "查询群聊详情")
    public Result<GroupVo> get(@PathVariable Long groupId){
        GroupVo groupVo = groupService.getById(groupId);

        return Result.ok(groupVo);
    }

    @GetMapping("/list")
    @Operation(summary = "分页获取群聊列表")
    public Result<PageResult> list(int pageNum, int pageSize){
        PageResult pageResult = groupService.list(pageNum, pageSize);

        return Result.ok(pageResult);
    }

    @PutMapping()
    @Operation(summary = "更新群聊信息")
    public Result update(@RequestBody @Valid GroupUpdateDto groupUpdateDto){
        groupService.update(groupUpdateDto);

        return Result.ok();
    }

    @DeleteMapping("/{groupId}")
    @Operation(summary = "删除群聊")
    public Result delete(@PathVariable Long groupId){
        groupService.delete(groupId);

        return Result.ok();
    }
}
