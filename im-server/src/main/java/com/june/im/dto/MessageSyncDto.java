package com.june.im.dto;

import com.june.im.common.exception.BizException;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class MessageSyncDto {

    @NotNull(message = "同步游标不能为空")
    @Min(value = 0, message = "同步游标不能小于0")
    @Schema(description = "已完整保存的同步位置，首次为0")
    private Long afterSeq = 0L;

    @Min(value = 0, message = "同步上界不能小于0")
    @Schema(description = "首轮可不传，后续页携带服务端返回的上界")
    private Long upperSeq;

    @NotNull(message = "分页数量不能为空")
    @Min(value = 1, message = "分页数量不能小于1")
    @Max(value = 100, message = "分页数量不能大于100")
    private Integer limit = 50;

    /** 上界只使用数据库中已经提交的位置，不能使用 Redis 已分配的序号。 */
    public long resolveUpperSeq(long latestSeq) {
        long upper = upperSeq == null ? latestSeq : upperSeq;
        if (afterSeq < 0 || afterSeq > upper || upper > latestSeq) {
            throw new BizException("同步游标或上界无效");
        }
        return upper;
    }
}
