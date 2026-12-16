package com.xh.bi.framework.common;

import cn.dev33.satoken.exception.NotPermissionException;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.MissingServletRequestParameterException;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GlobalExceptionHandlerTest {

    @Test
    void notPermissionMapsTo403() {
        var response = new GlobalExceptionHandler()
            .handleNotPermission(new NotPermissionException("workhours:view", "login"));

        assertEquals(403, response.getStatusCode().value());
        assertEquals(403, response.getBody().code());
        assertEquals("无访问权限，请联系管理员开通", response.getBody().msg());
    }

    @Test
    void missingRequestParameterMapsTo400() {
        var response = new GlobalExceptionHandler()
            .handleBadParameter(new MissingServletRequestParameterException("page", "int"));

        assertEquals(400, response.getStatusCode().value());
        assertEquals(400, response.getBody().code());
        assertEquals("请求参数格式不正确", response.getBody().msg());
    }
}
