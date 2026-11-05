package com.june.im.config.properties;

import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "im.outbox")
public class OutboxProperties {
    @Min(1)
    private long scanIntervalMs = 1000;
    @Min(1)
    private int batchSize = 100;
    @Min(1)
    private int workerThreads = 4;
    @Min(1)
    private int queueCapacity = 200;
    @Min(1)
    private long confirmTimeoutMs = 5000;
    @Min(1)
    private long leaseSeconds = 60;
}
