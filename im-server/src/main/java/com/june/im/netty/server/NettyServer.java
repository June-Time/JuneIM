package com.june.im.netty.server;

public interface NettyServer {
    void start();

    void stopAccepting();

    void stop();
}
