package com.june.im;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.EnableAspectJAutoProxy;

@SpringBootApplication
@EnableAspectJAutoProxy(exposeProxy = true)
public class JuneImApplication {

    public static void main(String[] args) {
        SpringApplication.run(JuneImApplication.class, args);
    }

}
