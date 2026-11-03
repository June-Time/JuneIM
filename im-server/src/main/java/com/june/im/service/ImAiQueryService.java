package com.june.im.service;

import com.june.im.contract.AiChatMessage;
import com.june.im.contract.AiFileInfo;
import com.june.im.contract.AiGroupInfo;
import com.june.im.contract.AiUserInfo;
import com.june.im.contract.ChatSearchRequest;

import java.util.List;

/**
 * 面向 AI 的 IM 查询，身份来自当前请求，资源权限在查询前检查。
 */
public interface ImAiQueryService {

    AiUserInfo currentUser();

    AiUserInfo userById(Long userId);

    AiUserInfo userByUsername(String username);

    List<AiUserInfo> searchUsers(String keyword, int limit);

    AiGroupInfo groupById(Long groupId);

    List<AiGroupInfo> groupsByName(String name);

    List<AiGroupInfo> searchGroups(String keyword);

    List<AiChatMessage> searchPrivate(ChatSearchRequest request);

    List<AiChatMessage> searchGroup(ChatSearchRequest request);

    List<AiFileInfo> filesByName(String fileName);
}
