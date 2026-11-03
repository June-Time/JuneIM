package com.june.im.aiapp;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.EnableAspectJAutoProxy;

@SpringBootApplication(scanBasePackages = "com.june.im")
@EnableAspectJAutoProxy(exposeProxy = true)
@MapperScan(basePackages = "com.june.im.mapper")
public class AiServerApplication {
    public static void main(String[] args) {
        SpringApplication.run(AiServerApplication.class, args);
    }
}
