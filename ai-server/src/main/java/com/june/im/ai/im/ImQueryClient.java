package com.june.im.ai.im;

import com.june.im.contract.AiChatMessage;
import com.june.im.contract.AiFileInfo;
import com.june.im.contract.AiGroupInfo;
import com.june.im.contract.AiUserInfo;
import com.june.im.contract.ChatSearchRequest;

import java.util.List;

public interface ImQueryClient {
    AiUserInfo currentUser();
    AiUserInfo userById(Long userId);
    AiUserInfo userByUsername(String username);
    List<AiUserInfo> searchUsers(String keyword);
    AiGroupInfo groupById(Long groupId);
    List<AiGroupInfo> groupsByName(String name);
    List<AiGroupInfo> searchGroups(String keyword);
    List<AiChatMessage> searchPrivate(ChatSearchRequest request);
    List<AiChatMessage> searchGroup(ChatSearchRequest request);
    List<AiFileInfo> recentFiles();
    List<AiFileInfo> filesByName(String fileName);
}
