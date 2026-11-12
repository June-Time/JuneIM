package com.june.im.netty.outbox;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.june.im.config.properties.OutboxProperties;
import com.june.im.entity.MessageOutbox;
import com.june.im.mapper.MessageOutboxMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Service
@Slf4j
@RequiredArgsConstructor
public class OutboxPublisher {
    private final MessageOutboxMapper messageOutboxMapper;
    private final RabbitTemplate rabbitTemplate;
    private final OutboxProperties outboxProperties;

    /** 每次 Mapper 调用独立提交，绝不在等待网络确认时占用数据库事务。 */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void publish(Long id) {
        String token = UUID.randomUUID().toString();
        LocalDateTime claimTime = LocalDateTime.now();
        // 抢占条件和状态变更在同一条 UPDATE 中完成，复用同一时间判断到期和计算租约。
        int claimed = messageOutboxMapper.update(Wrappers.<MessageOutbox>lambdaUpdate()
                .eq(MessageOutbox::getId, id)
                .eq(MessageOutbox::getStatus, 0)
                .le(MessageOutbox::getNextRetryTime, claimTime)
                .set(MessageOutbox::getStatus, 1)
                .set(MessageOutbox::getLockToken, token)
                .set(MessageOutbox::getLockUntil, claimTime.plusSeconds(outboxProperties.getLeaseSeconds()))
                .setIncrBy(MessageOutbox::getAttemptCount, 1)
                .set(MessageOutbox::getUpdateTime, claimTime));
        if (claimed != 1) {
            return;
        }
        MessageOutbox outbox = messageOutboxMapper.selectById(id);
        if (outbox == null || !token.equals(outbox.getLockToken())) {
            return;
        }

        String failure;
        try {
            MessageProperties messageProperties = new MessageProperties();
            messageProperties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            messageProperties.setContentEncoding(StandardCharsets.UTF_8.name());
            messageProperties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            messageProperties.setMessageId(id.toString());
            Message message = new Message(outbox.getPayload().getBytes(StandardCharsets.UTF_8), messageProperties);
            CorrelationData correlation = new CorrelationData(id + ":" + token);
            rabbitTemplate.send(outbox.getExchangeName(), outbox.getRoutingKey(), message, correlation);
            CorrelationData.Confirm confirm = correlation.getFuture()
                    .get(outboxProperties.getConfirmTimeoutMs(), TimeUnit.MILLISECONDS);
            // Spring AMQP 在完成 confirm future 前设置 returned；ACK 也可能伴随 NO_ROUTE。
            if (correlation.getReturned() != null) {
                failure = "消息被消息代理退回, replyCode = " + correlation.getReturned().getReplyCode();
            } else if (!confirm.ack()) {
                failure = "消息代理返回NACK";
            } else {
                failure = null;
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            failure = "消息发布被中断，投递结果未知";
        } catch (TimeoutException exception) {
            failure = "消息发布确认超时，投递结果未知";
        } catch (RuntimeException | ExecutionException exception) {
            // 不保存供应方异常正文，避免消息内容或连接凭据进入日志和本地消息表。
            failure = "消息发布失败, exceptionType = " + exception.getClass().getSimpleName();
        }

        LocalDateTime completedTime = LocalDateTime.now();
        if (failure != null) {
            long delay = retryDelaySeconds(outbox.getAttemptCount());
            int updated = messageOutboxMapper.update(Wrappers.<MessageOutbox>lambdaUpdate()
                    .eq(MessageOutbox::getId, id)
                    .eq(MessageOutbox::getStatus, 1)
                    .eq(MessageOutbox::getLockToken, token)
                    .set(MessageOutbox::getStatus, 0)
                    .set(MessageOutbox::getLockToken, null)
                    .set(MessageOutbox::getLockUntil, null)
                    .set(MessageOutbox::getLastError, failure)
                    .set(MessageOutbox::getNextRetryTime, completedTime.plusSeconds(delay))
                    .set(MessageOutbox::getUpdateTime, completedTime));
            if (updated == 1) {
                log.warn("本地消息发布待重试, id = {}, attempt = {}, delaySeconds = {}, reason = {}",
                        id, outbox.getAttemptCount(), delay, failure);
            }
            return;
        }

        // 确认成功后的数据库写入失败时保持 SENDING，由租约恢复；不提前当作发送失败。
        int updated = messageOutboxMapper.update(Wrappers.<MessageOutbox>lambdaUpdate()
                .eq(MessageOutbox::getId, id)
                .eq(MessageOutbox::getStatus, 1)
                .eq(MessageOutbox::getLockToken, token)
                .set(MessageOutbox::getStatus, 2)
                .set(MessageOutbox::getLockToken, null)
                .set(MessageOutbox::getLockUntil, null)
                .set(MessageOutbox::getLastError, null)
                .set(MessageOutbox::getSentTime, completedTime)
                .set(MessageOutbox::getUpdateTime, completedTime));
        if (updated == 1) {
            log.info("本地消息发布成功, id = {}, attempt = {}", id, outbox.getAttemptCount());
        }
    }

    static long retryDelaySeconds(int attemptCount) {
        // 仅在抢占成功后调用，attemptCount 已由数据库递增，至少为 1。
        return Math.min(60L, 1L << Math.min(6, attemptCount - 1));
    }
}
