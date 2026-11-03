package com.june.im.ai.im;

import com.june.im.common.context.UserContext;
import com.june.im.common.exception.BizException;
import com.june.im.contract.AiChatMessage;
import com.june.im.contract.AiFileInfo;
import com.june.im.contract.AiGroupInfo;
import com.june.im.contract.AiUserInfo;
import com.june.im.contract.ChatSearchRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClient;

import java.util.List;

@RequiredArgsConstructor
public class HttpImQueryClient implements ImQueryClient {

    private static final ParameterizedTypeReference<List<AiUserInfo>> USERS = new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<List<AiGroupInfo>> GROUPS = new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<List<AiChatMessage>> MESSAGES = new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<List<AiFileInfo>> FILES = new ParameterizedTypeReference<>() {};

    private final RestClient restClient;

    @Override
    public AiUserInfo currentUser() {
        return restClient.get()
                .uri("/internal/ai/users/me")
                .headers(this::authorize)
                .retrieve()
                .body(AiUserInfo.class);
    }

    @Override
    public AiUserInfo userById(Long userId) {
        return restClient.get()
                .uri("/internal/ai/users/{userId}", userId)
                .headers(this::authorize)
                .retrieve()
                .body(AiUserInfo.class);
    }

    @Override
    public AiUserInfo userByUsername(String username) {
        return restClient.get()
                .uri(uri -> uri.path("/internal/ai/users/by-username").queryParam("username", username).build())
                .headers(this::authorize)
                .retrieve()
                .body(AiUserInfo.class);
    }

    @Override
    public List<AiUserInfo> searchUsers(String keyword) {
        return restClient.get()
                .uri(uri -> uri.path("/internal/ai/users/search")
                        .queryParam("keyword", keyword).queryParam("limit", 10).build())
                .headers(this::authorize)
                .retrieve()
                .body(USERS);
    }

    @Override
    public AiGroupInfo groupById(Long groupId) {
        return restClient.get()
                .uri("/internal/ai/groups/{groupId}", groupId)
                .headers(this::authorize)
                .retrieve()
                .body(AiGroupInfo.class);
    }

    @Override
    public List<AiGroupInfo> groupsByName(String name) {
        return restClient.get()
                .uri(uri -> uri.path("/internal/ai/groups/by-name").queryParam("name", name).build())
                .headers(this::authorize)
                .retrieve()
                .body(GROUPS);
    }

    @Override
    public List<AiGroupInfo> searchGroups(String keyword) {
        return restClient.get()
                .uri(uri -> uri.path("/internal/ai/groups/search").queryParam("keyword", keyword).build())
                .headers(this::authorize)
                .retrieve()
                .body(GROUPS);
    }

    @Override
    public List<AiChatMessage> searchPrivate(ChatSearchRequest request) {
        return restClient.post()
                .uri("/internal/ai/chat/private/search")
                .headers(this::authorize)
                .body(request)
                .retrieve()
                .body(MESSAGES);
    }

    @Override
    public List<AiChatMessage> searchGroup(ChatSearchRequest request) {
        return restClient.post()
                .uri("/internal/ai/chat/group/search")
                .headers(this::authorize)
                .body(request)
                .retrieve()
                .body(MESSAGES);
    }

    @Override
    public List<AiFileInfo> recentFiles() {
        return restClient.get()
                .uri("/internal/ai/files/recent")
                .headers(this::authorize)
                .retrieve()
                .body(FILES);
    }

    @Override
    public List<AiFileInfo> filesByName(String fileName) {
        return restClient.get()
                .uri(uri -> uri.path("/internal/ai/files/by-name").queryParam("fileName", fileName).build())
                .headers(this::authorize)
                .retrieve()
                .body(FILES);
    }

    private void authorize(HttpHeaders headers) {
        String token = UserContext.getToken();
        if (token == null || token.isBlank()) {
            throw new BizException("用户未登录");
        }
        headers.setBearerAuth(token);
    }
}
