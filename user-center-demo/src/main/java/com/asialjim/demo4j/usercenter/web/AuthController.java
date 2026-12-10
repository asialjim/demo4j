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
package com.asialjim.demo4j.usercenter.web;

import com.asialjim.demo4j.usercenter.dto.LoginCmd;
import com.asialjim.demo4j.usercenter.po.UserEntity;
import com.asialjim.demo4j.usercenter.service.UserService;
import com.asialjim.demo4j.usercenter.support.PasswordHasher;
import com.asialjim.standard4j.exception.SimpleResCode;
import com.asialjim.standard4j.result.Result;
import com.asialjim.web4j.mvc.config.Web4jProperties;
import com.asialjim.web4j.mvc.credential.Web4jSessionContext;
import com.asialjim.web4j.session.SessionToken;
import com.asialjim.web4j.session.Web4jAuthenticator;
import com.asialjim.web4j.session.Web4jSession;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.server.autoconfigure.ServerProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 认证接口 —— web4j 会话令牌的签发与销毁。
 *
 * <p>登录成功返回 {@code {token, csrf}}：
 * <ul>
 *   <li>{@code token} 放请求头 {@code x-web4j-token}，读请求就需要</li>
 *   <li>{@code csrf} 放请求头 {@code x-web4j-csrf}，只有写请求（POST/PUT/DELETE）需要</li>
 * </ul>
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/auth")
public class AuthController {

    private static final SimpleResCode BAD_CREDENTIALS = new SimpleResCode("UC.AUTH.BAD_CREDENTIALS", "用户名或密码错误", 401);

    private final UserService userService;
    private final Web4jAuthenticator authenticator;
    private final Web4jProperties web4jProperties;
    private final ServerProperties serverProperties;

    /**
     * 登录。
     *
     * <p>密码比对用 SHA-256——demo 够用，生产环境应该用 bcrypt / argon2。
     */
    @PostMapping("/login")
    public ResponseEntity<Result<SessionToken>> login(@RequestBody LoginCmd cmd) {
        UserEntity user = userService.findByUsername(cmd.username());

        if (user == null || !PasswordHasher.matches(cmd.password(), user.getPassword())) {
            return ResponseEntity.status(BAD_CREDENTIALS.getStatus())
                    .body(Result.fail(BAD_CREDENTIALS));
        }

        if (!Boolean.TRUE.equals(user.getEnabled())) {
            return ResponseEntity.status(403)
                    .body(
                            Result.fail(new SimpleResCode("UC.AUTH.DISABLED", "账号已禁用", 403))
                    );
        }

        Web4jSession session = new Web4jSession();
        session.setUserid(String.valueOf(user.getId()));
        session.setAppid("user-center-demo");
        session.setLoginTime(LocalDateTime.now());
        if (user.getRoles() != null)
            session.setRoles(new java.util.LinkedHashSet<>(java.util.List.of(user.getRoles().split(","))));

        SessionToken token = authenticator.login(session);
        log.debug("[auth]-登录-userid={} username={}", user.getId(), user.getUsername());
        List<ResponseCookie> cookies = new ArrayList<>();
        ResponseCookie tokenCookie = ResponseCookie.from(web4jProperties.getSession().getTokenKey(), token.token())
                .domain("localhost").path("/")
                .maxAge(Duration.ofHours(2)).httpOnly(false).secure(false).sameSite("Lax").build();
        ResponseCookie csrfCookie = ResponseCookie.from(web4jProperties.getSession().getCsrfKey(), token.csrf())
                .domain("localhost").path("/")
                .maxAge(Duration.ofHours(2)).httpOnly(false).secure(false).sameSite("Lax").build();
        cookies.add(tokenCookie);
        cookies.add(csrfCookie);

        String[] cookieStr = new String[2];
        for (int i = 0; i < cookies.size(); i++) {
            cookieStr[i] = cookies.get(i).toString();
        }

        // 登录成功是 200 —— 这里曾经误写成 BAD_CREDENTIALS.getStatus()（401），
        // 导致"登录成功但响应码是 401"，前端拿不到 data 里的 token
        return ResponseEntity
                .status(HttpStatus.OK)
                .header(HttpHeaders.SET_COOKIE, cookieStr)
                .body(Result.ok(token));
    }

    /**
     * 登出：删掉会话。令牌本身不用处理——它指向的 sessionId 已经不存在了
     */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        // Web4jSessionContext.get(...) 需要请求对象——它从 request attribute 里取
        Web4jSession session = Web4jSessionContext.get(request);

        // Web4jAuthenticator.logout(...) 收的是 SessionToken（令牌本身）；
        // 会话对象里存了令牌副本，取出来用。会话不存在就没什么可登出的。
        if (session != null)
            authenticator.logout(new SessionToken(session.getToken(), null));

        log.debug("[auth]-登出");
        int port = Optional.ofNullable(serverProperties.getPort()).orElse(80);
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, "http://localhost:%d/".formatted(port)).build();
    }


    /**
     * 当前会话对应的用户。
     *
     * <p>认证信息有两个读取位置，都能用：
     * <ul>
     *   <li>{@code SecurityContextHolder} 的 principal（Spring Security 风格）</li>
     *   <li>{@code Web4jSessionContext.require(request)}（web4j 风格，不依赖 Security 类型）</li>
     * </ul>
     * 这里用后者，因为它不引入 Spring Security 的依赖。
     */
    @GetMapping("/me")
    public UserEntity me(HttpServletRequest request) {
        Web4jSession session = Web4jSessionContext.require(request);
        return userService.findById(Long.valueOf(session.getUserid()));
    }

}
