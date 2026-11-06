package com.june.im.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.june.im.entity.MessageOutbox;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface MessageOutboxMapper extends BaseMapper<MessageOutbox> {
}
