package com.june.im.netty.outbox;

import com.june.im.config.properties.OutboxProperties;
import com.june.im.contract.OutboxMessageCreated;
import com.june.im.mapper.MessageOutboxMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;

@Component
@Slf4j
public class OutboxDispatcher {
    private final MessageOutboxMapper mapper;
    private final OutboxPublisher publisher;
    private final Executor executor;
    private final OutboxProperties properties;
    private final Set<Long> scheduled = ConcurrentHashMap.newKeySet();

    public OutboxDispatcher(MessageOutboxMapper mapper, OutboxPublisher publisher,
                            @Qualifier("outboxExecutor") Executor executor, OutboxProperties properties) {
        this.mapper = mapper;
        this.publisher = publisher;
        this.executor = executor;
        this.properties = properties;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onMessageCreated(OutboxMessageCreated event) {
        submit(event.id());
    }

    @Scheduled(fixedDelayString = "${im.outbox.scan-interval-ms:1000}")
    public void dispatchDueMessages() {
        try {
            for (Long id : mapper.findExpiredIds(properties.getBatchSize())) {
                mapper.recoverExpired(id);
            }
            for (Long id : mapper.findDueIds(properties.getBatchSize())) {
                submit(id);
            }
        } catch (RuntimeException exception) {
            log.warn("本地消息扫描失败, reason = {}", exception.getClass().getSimpleName());
        }
    }

    private void submit(Long id) {
        if (!scheduled.add(id)) {
            return;
        }
        try {
            executor.execute(() -> {
                try {
                    publisher.publish(id);
                } catch (RuntimeException exception) {
                    log.warn("本地消息发布任务异常, id = {}, reason = {}", id, exception.getClass().getSimpleName());
                } finally {
                    scheduled.remove(id);
                }
            });
        } catch (RuntimeException exception) {
            scheduled.remove(id);
            // 提交后仅安排任务，失败由持久化记录兜底，不使已提交的 HTTP 请求报错。
            log.warn("本地消息任务提交失败，等待扫描补偿, id = {}, reason = {}", id, exception.getClass().getSimpleName());
        }
    }
}
