package com.june.im.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.june.im.entity.MessageOutbox;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface MessageOutboxMapper extends BaseMapper<MessageOutbox> {
    @Select("""
            SELECT id FROM im_message_outbox
            WHERE status = 0 AND next_retry_time <= CURRENT_TIMESTAMP(3)
            ORDER BY next_retry_time, id LIMIT #{limit}
            """)
    List<Long> findDueIds(@Param("limit") int limit);

    @Select("""
            SELECT id FROM im_message_outbox
            WHERE status = 1 AND lock_until <= CURRENT_TIMESTAMP(3)
            ORDER BY lock_until, id LIMIT #{limit}
            """)
    List<Long> findExpiredIds(@Param("limit") int limit);

    @Update("""
            UPDATE im_message_outbox
            SET status = 1, lock_token = #{token},
                lock_until = TIMESTAMPADD(SECOND, #{leaseSeconds}, CURRENT_TIMESTAMP(3)),
                attempt_count = attempt_count + 1, update_time = CURRENT_TIMESTAMP(3)
            WHERE id = #{id} AND status = 0 AND next_retry_time <= CURRENT_TIMESTAMP(3)
            """)
    int claim(@Param("id") Long id, @Param("token") String token, @Param("leaseSeconds") long leaseSeconds);

    @Update("""
            UPDATE im_message_outbox
            SET status = 0, lock_token = NULL, lock_until = NULL,
                next_retry_time = CURRENT_TIMESTAMP(3), update_time = CURRENT_TIMESTAMP(3),
                last_error = 'Publish lease expired; delivery outcome unknown'
            WHERE id = #{id} AND status = 1 AND lock_until <= CURRENT_TIMESTAMP(3)
            """)
    int recoverExpired(@Param("id") Long id);

    @Update("""
            UPDATE im_message_outbox
            SET status = 2, lock_token = NULL, lock_until = NULL, last_error = NULL,
                sent_time = CURRENT_TIMESTAMP(3), update_time = CURRENT_TIMESTAMP(3)
            WHERE id = #{id} AND status = 1 AND lock_token = #{token}
            """)
    int markSent(@Param("id") Long id, @Param("token") String token);

    @Update("""
            UPDATE im_message_outbox
            SET status = 0, lock_token = NULL, lock_until = NULL,
                next_retry_time = TIMESTAMPADD(SECOND, #{delaySeconds}, CURRENT_TIMESTAMP(3)),
                last_error = #{error}, update_time = CURRENT_TIMESTAMP(3)
            WHERE id = #{id} AND status = 1 AND lock_token = #{token}
            """)
    int retryLater(@Param("id") Long id, @Param("token") String token,
                   @Param("delaySeconds") long delaySeconds, @Param("error") String error);
}
