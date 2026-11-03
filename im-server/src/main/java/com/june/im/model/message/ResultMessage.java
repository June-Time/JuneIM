package com.june.im.model.message;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResultMessage<T> {
    private Long senderId;

    private List<Long> receiverIdList;

    private Integer code;

    private T data;
}
