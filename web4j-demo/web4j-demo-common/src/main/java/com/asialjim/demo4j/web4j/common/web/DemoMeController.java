/*
 * Copyright 2014-2026 <a href="mailto:asialjim@hotmail.com">Asial Jim</a>
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.asialjim.demo4j.web4j.common.web;

import com.asialjim.standard4j.exception.BusinessException;
import com.asialjim.standard4j.exception.SystemErrorCode;
import com.asialjim.standard4j.result.Result;
import com.asialjim.web4j.mvc.credential.Web4jSessionContext;
import com.asialjim.web4j.session.Web4jSession;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 需要登录的接口，兼做响应包装与异常映射的验证。
 *
 * @author <a href="mailto:asialjim@hotmail.com">Asial Jim</a>
 */
@RestController
@RequestMapping("/demo")
public class DemoMeController {

    /**
     * 当前用户。
     *
     * <p>{@code Web4jSessionContext.require} 在没有会话时抛
     * {@code SessionErrorCode.LOGIN_REQUIRED}，由 {@code ExceptionAdvice}
     * 映射成 401 + 统一响应体——业务代码不用自己拼错误响应。
     *
     * @param request 请求
     * @return 当前会话
     */
    @GetMapping("/me")
    public Result<Map<String, Object>> me(HttpServletRequest request) {
        Web4jSession session = Web4jSessionContext.require(request);

        return Result.ok(Map.of(
                "sessionId", session.getId(),
                "userid", session.getUserid(),
                "roles", List.copyOf(session.getRoles() == null ? List.of() : session.getRoles()),
                "permissions", List.copyOf(session.getPermissions() == null ? List.of() : session.getPermissions())));
    }

    /**
     * 公开接口，验证 {@code web4j.access.permit-all} 生效。
     *
     * @return 问候
     */
    @GetMapping("/public/hello")
    public Result<String> hello() {
        return Result.ok("hello");
    }

    /**
     * 抛业务异常，验证 {@code ExceptionAdvice} 的映射。
     *
     * @param code 业务码
     * @return 不会返回
     */
    @GetMapping("/boom/business")
    public Result<Void> boomBusiness(@RequestParam(defaultValue = "DEMO.BOOM") String code) {
        throw new BusinessException(new SimpleCode(code, "演示用的业务异常", 422));
    }

    /**
     * 抛未映射的异常，验证兜底。
     *
     * @return 不会返回
     */
    @GetMapping("/boom/unmapped")
    public Result<Void> boomUnmapped() {
        throw new IllegalStateException("没人处理这个异常");
    }

    /**
     * 抛 Error，验证 {@code ExceptionAdvice} 能不能接住。
     *
     * @return 不会返回
     */
    @GetMapping("/boom/error")
    public Result<Void> boomError() {
        throw new OutOfMemoryError("演示用");
    }

    /**
     * 抛系统级业务异常。
     *
     * @return 不会返回
     */
    @GetMapping("/boom/system")
    public Result<Void> boomSystem() {
        throw SystemErrorCode.SYSTEM_BUSY.ex();
    }

    /**
     * 演示用的动态响应码。
     *
     * @param code   业务码
     * @param msg    提示
     * @param status HTTP 状态码
     */
    private record SimpleCode(String code, String msg, int status)
            implements com.asialjim.standard4j.exception.ResCode {

        @Override
        public String getCode() {
            return this.code;
        }

        @Override
        public String getLabel() {
            return this.msg;
        }

        @Override
        public int getStatus() {
            return this.status;
        }
    }
}
