package com.june.im.netty.outbox;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.june.im.config.properties.OutboxProperties;
import com.june.im.contract.OutboxMessageCreated;
import com.june.im.entity.MessageOutbox;
import com.june.im.mapper.MessageOutboxMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDateTime;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;

@Component
@Slf4j
public class OutboxDispatcher {
    private final MessageOutboxMapper messageOutboxMapper;
    private final OutboxPublisher outboxPublisher;
    private final Executor outboxExecutor;
    private final OutboxProperties outboxProperties;
    private final Set<Long> scheduled = ConcurrentHashMap.newKeySet();

    public OutboxDispatcher(MessageOutboxMapper messageOutboxMapper, OutboxPublisher outboxPublisher,
                            @Qualifier("outboxExecutor") Executor outboxExecutor,
                            OutboxProperties outboxProperties) {
        this.messageOutboxMapper = messageOutboxMapper;
        this.outboxPublisher = outboxPublisher;
        this.outboxExecutor = outboxExecutor;
        this.outboxProperties = outboxProperties;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onMessageCreated(OutboxMessageCreated event) {
        submit(event.id());
    }

    @Scheduled(fixedDelayString = "${im.outbox.scan-interval-ms:1000}")
    public void dispatchDueMessages() {
        try {
            LocalDateTime scanTime = LocalDateTime.now();
            Page<MessageOutbox> expiredPage = messageOutboxMapper.selectPage(new Page<>(1, outboxProperties.getBatchSize(), false),
                    Wrappers.<MessageOutbox>lambdaQuery()
                            .select(MessageOutbox::getId)
                            .eq(MessageOutbox::getStatus, 1)
                            .le(MessageOutbox::getLockUntil, scanTime)
                            .orderByAsc(MessageOutbox::getLockUntil, MessageOutbox::getId));
            for (MessageOutbox outbox : expiredPage.getRecords()) {
                LocalDateTime recoveryTime = LocalDateTime.now();
                // 更新时再次校验租约，避免把扫描后已完成或已被其他实例接管的记录重置。
                messageOutboxMapper.update(Wrappers.<MessageOutbox>lambdaUpdate()
                        .eq(MessageOutbox::getId, outbox.getId())
                        .eq(MessageOutbox::getStatus, 1)
                        .le(MessageOutbox::getLockUntil, recoveryTime)
                        .set(MessageOutbox::getStatus, 0)
                        .set(MessageOutbox::getLockToken, null)
                        .set(MessageOutbox::getLockUntil, null)
                        .set(MessageOutbox::getLastError, "消息发布租约已过期，投递结果未知")
                        .set(MessageOutbox::getNextRetryTime, recoveryTime)
                        .set(MessageOutbox::getUpdateTime, recoveryTime));
            }
            Page<MessageOutbox> duePage = messageOutboxMapper.selectPage(new Page<>(1, outboxProperties.getBatchSize(), false),
                    Wrappers.<MessageOutbox>lambdaQuery()
                            .select(MessageOutbox::getId)
                            .eq(MessageOutbox::getStatus, 0)
                            .le(MessageOutbox::getNextRetryTime, LocalDateTime.now())
                            .orderByAsc(MessageOutbox::getNextRetryTime, MessageOutbox::getId));
            for (MessageOutbox outbox : duePage.getRecords()) {
                submit(outbox.getId());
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
            outboxExecutor.execute(() -> {
                try {
                    outboxPublisher.publish(id);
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
