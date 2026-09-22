package com.june.im.common.result;

import lombok.Data;

import java.io.Serializable;

@Data
public class Result<R> implements Serializable {
    private int code;
    private String msg;
    private R data;
    public static <R> Result<R> ok(){
        Result<R> result = new Result<R>();
        result.code = 0;
        result.msg = "success";
        return result;
    }

    public static <R> Result<R> ok(String msg){
        Result<R> result = new Result<R>();
        result.code = 0;
        result.msg = msg;
        return result;
    }

    public static <R> Result<R> ok(R data){
        Result<R> result = new Result<R>();
        result.code = 0;
        result.msg = "success";
        result.data = data;
        return result;
    }

    public static <R> Result<R> okData(R data){
        Result<R> result = new Result<R>();
        result.code = 0;
        result.msg = "success";
        result.data = data;
        return result;
    }

    public static <R> Result<R> ok(String msg,R data){
        Result<R> result = new Result<R>();
        result.code = 0;
        result.msg = msg;
        result.data = data;
        return result;
    }

    public static <R> Result<R> error(){
        Result result = new Result<>();
        result.code = 50000;
        result.msg = "error";
        return result;
    }

    public static <R> Result<R> error(int code){
        Result<R> result = new Result<R>();
        result.code = code;
        result.msg = "error";
        return result;
    }

    public static <R> Result<R> error(String msg){
        Result<R> result = new Result<R>();
        result.code = 50000;
        result.msg = msg;
        return result;
    }

    public static <R> Result<R> error(int code, String msg){
        Result<R> result = new Result<R>();
        result.code = code;
        result.msg = msg;
        return result;
    }
}
