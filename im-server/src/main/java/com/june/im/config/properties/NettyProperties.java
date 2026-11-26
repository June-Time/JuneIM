package com.june.im.config.properties;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "im.netty")
public class NettyProperties {
    @Min(1)
    @Max(65535)
    private int port = 8090;
    @NotBlank
    private String path = "/im";
    @Min(1)
    private int readerIdleSeconds = 120;
    @Valid
    private Routing routing = new Routing();

    @Getter
    @Setter
    public static class Routing {
        @Min(1)
        private int routeTtlSeconds = 120;
        @Min(1)
        private long confirmTimeoutMs = 5000;
        /** 等待 Netty 本地写出结果的上限，不代表客户端接收超时。 */
        @Min(1)
        private long writeTimeoutMs = 5000;
        /** 同一连接的成功写出去重窗口，命中时不续期。 */
        @Min(1)
        private long dedupTtlSeconds = 86400;
        @Min(1)
        private int maxAttempts = 3;
        @Min(0)
        private int maxReroutes = 1;
        @Min(1)
        private int controlThreads = 2;
        @Min(1)
        private int controlQueueCapacity = 200;
    }
}
