package com.june.im.netty.task;

public abstract class AbstractPullMessageTask<T> {

    public abstract void pullMessage(T data);
}
