package com.june.im.netty.processor;

import cn.hutool.json.JSONUtil;
import io.netty.channel.ChannelHandlerContext;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;

public abstract class AbstractMessageProcessor<T> {

    public void process(ChannelHandlerContext ctx, T data){}

    public void process(T data){}

    public abstract T transform(Object data);

}
