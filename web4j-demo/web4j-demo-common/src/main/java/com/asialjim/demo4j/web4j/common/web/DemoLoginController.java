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

import com.asialjim.standard4j.result.Result;
import com.asialjim.web4j.session.SessionToken;
import com.asialjim.web4j.session.SessionTokenUtil;
import com.asialjim.web4j.session.Web4jAuthenticator;
import com.asialjim.web4j.session.Web4jSession;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 登录与登出。
 *
 * <p>演示 web4j 的会话生命周期：{@code login} 建会话发凭证，后续请求带着凭证来，
 * {@code Web4jAuthenticator} 校验后把 {@link Web4jSession} 放进请求作用域，
 * 业务通过 {@code Web4jSessionContext} 取。
 *
 * <p><b>凭证怎么带回来</b>由各 demo 的 {@code web4j.access.source} 决定：
 * {@code header} 模式下客户端把 {@code x-web4j-token} / {@code x-web4j-csrf}
 * 放进请求头；{@code cookie} 模式下浏览器自动携带。
 *
 * @author <a href="mailto:asialjim@hotmail.com">Asial Jim</a>
 */
@RestController
@RequestMapping("/demo/auth")
public class DemoLoginController {

    private final Web4jAuthenticator authenticator;

    /**
     * @param authenticatorProvider 认证器；没配 {@code web4j.session.secret} 时不存在
     */
    public DemoLoginController(ObjectProvider<Web4jAuthenticator> authenticatorProvider) {
        this.authenticator = Objects.requireNonNull(authenticatorProvider.getIfAvailable());
    }

    /**
     * 登录。
     *
     * @param request 用户名与角色
     * @return 一对凭证
     */
    @PostMapping("/login")
    public Result<LoginRes> login(@RequestBody LoginReq request) {
        Web4jSession session = new Web4jSession();
        session.setUserid(request.username());
        session.setRoles(new LinkedHashSet<>(
                request.roles() == null ? Set.of("USER") : request.roles()));
        session.setPermissions(new LinkedHashSet<>(
                request.permissions() == null ? Set.of("demo:read") : request.permissions()));

        SessionToken token = this.authenticator.login(session);

        return Result.ok(new LoginRes(
                session.getId(), session.getUserid(),
                token.token(), token.csrf(),
                List.copyOf(session.getRoles()),
                List.copyOf(session.getPermissions())));
    }

    /**
     * 登出。
     *
     * @param token 访问令牌与 CSRF
     * @return 空成功
     */
    @PostMapping("/logout")
    public Result<Void> logout(@RequestBody SessionToken token) {
        this.authenticator.logout(token);
        return Result.ok();
    }

    /**
     * 生成一个随机的会话编号，用于构造 {@code SessionToken}。
     *
     * @return 编号
     */
    @GetMapping("/new-session-id")
    public Result<String> newSessionId() {
        return Result.ok(SessionTokenUtil.newSessionId());
    }

    /**
     * 登录请求。
     *
     * @param username    用户名
     * @param roles       角色
     * @param permissions 权限
     */
    public record LoginReq(String username, Set<String> roles, Set<String> permissions) {
    }

    /**
     * 登录响应。
     *
     * @param sessionId   会话编号
     * @param userid      用户名
     * @param token       访问令牌
     * @param csrf        CSRF 令牌
     * @param roles       角色
     * @param permissions 权限
     */
    public record LoginRes(String sessionId, String userid, String token, String csrf,
                           List<String> roles, List<String> permissions) {
    }
}
