package com.june.im.controller;

import com.june.im.contract.AiChatMessage;
import com.june.im.contract.AiFileInfo;
import com.june.im.contract.AiGroupInfo;
import com.june.im.contract.AiUserInfo;
import com.june.im.contract.ChatSearchRequest;
import com.june.im.service.ImAiQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * AI 服务使用的只读 IM 查询边界。该接口沿用当前用户 JWT，不接收模型提供的身份。
 */
@RestController
@RequestMapping("/internal/ai")
@RequiredArgsConstructor
public class ImAiQueryController {

    private final ImAiQueryService imAiQueryService;

    @GetMapping("/users/me")
    public AiUserInfo currentUser() {
        return imAiQueryService.currentUser();
    }

    @GetMapping("/users/{userId}")
    public AiUserInfo userById(@PathVariable Long userId) {
        return imAiQueryService.userById(userId);
    }

    @GetMapping("/users/by-username")
    public AiUserInfo userByUsername(@RequestParam String username) {
        return imAiQueryService.userByUsername(username);
    }

    @GetMapping("/users/search")
    public List<AiUserInfo> searchUsers(@RequestParam String keyword,
                                       @RequestParam(defaultValue = "10") int limit) {
        return imAiQueryService.searchUsers(keyword, limit);
    }

    @GetMapping("/groups/{groupId}")
    public AiGroupInfo groupById(@PathVariable Long groupId) {
        return imAiQueryService.groupById(groupId);
    }

    @GetMapping("/groups/by-name")
    public List<AiGroupInfo> groupsByName(@RequestParam String name) {
        return imAiQueryService.groupsByName(name);
    }

    @GetMapping("/groups/search")
    public List<AiGroupInfo> searchGroups(@RequestParam String keyword) {
        return imAiQueryService.searchGroups(keyword);
    }

    @PostMapping("/chat/private/search")
    public List<AiChatMessage> searchPrivate(@RequestBody ChatSearchRequest request) {
        return imAiQueryService.searchPrivate(request);
    }

    @PostMapping("/chat/group/search")
    public List<AiChatMessage> searchGroup(@RequestBody ChatSearchRequest request) {
        return imAiQueryService.searchGroup(request);
    }

    @GetMapping("/files/recent")
    public List<AiFileInfo> recentFiles() {
        return imAiQueryService.filesByName(null);
    }

    @GetMapping("/files/by-name")
    public List<AiFileInfo> filesByName(@RequestParam(required = false) String fileName) {
        return imAiQueryService.filesByName(fileName);
    }
}
