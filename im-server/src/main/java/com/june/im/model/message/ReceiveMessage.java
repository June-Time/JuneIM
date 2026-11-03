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
public class ReceiveMessage<T> {
    private Integer type;

    private List<Long> receiverIdList;

    private T data;
}
