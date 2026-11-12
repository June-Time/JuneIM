package com.june.im.netty.task;

import org.springframework.amqp.core.Message;

public abstract class AbstractPullMessageTask<T> {

    public abstract void pullMessage(T data, Message message);
}
