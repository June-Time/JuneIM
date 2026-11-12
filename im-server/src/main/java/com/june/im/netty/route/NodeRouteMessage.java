package com.june.im.netty.route;

import com.june.im.model.message.SendMessage;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** 仅用于节点间通信，客户端继续接收原有 SendMessage。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NodeRouteMessage {
    public enum Command { DELIVER, CLOSE }

    private Command command;
    private SendMessage<Object> message;
    private List<Target> targets;
    private int rerouteCount;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Target {
        private Long userId;
        private String sessionId;
    }
}
