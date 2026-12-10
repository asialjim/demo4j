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
package com.asialjim.demo4j.usercenter.config;

import com.asialjim.web4j.mvc.config.Web4jProperties;
import com.asialjim.web4j.session.SessionStore;
import com.asialjim.web4j.session.Web4jAuthenticator;
import com.asialjim.web4j.session.Web4jSession;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.charset.StandardCharsets;

/**
 * {@link Web4jAuthenticator} 装配。
 *
 * <p>{@code Web4jAuthenticationFilter} 需要它，但它不是 {@code web4j} 自动配置出来的——
 * 因为密钥从哪来、{@link SessionStore} 用哪个实现，都是部署决策。
 */
@Configuration
public class SessionConfig {

    /**
     * 会话令牌的签名密钥。
     *
     * <p>读 {@code web4j.session.secret}——与 {@code Web4jProperties.Session} 用同一个配置项，
     * 不再自造 {@code demo.session.secret}。
     *
     * <p><b>至少 16 字节</b>，否则 {@link Web4jAuthenticator} 构造失败。
     * 生产环境必须从环境变量或 KMS 注入。
     *
     * <p>注意这个值是<b>明文</b>（直接 {@code getBytes}），不是 Base64——
     * 与 {@code web4j.internal.secret} 不同，后者会被 Base64 解码。
     */
    @Bean
    public Web4jAuthenticator web4jAuthenticator(SessionStore<Web4jSession> sessionStore,
                                                 Web4jProperties web4jProperties
    ) {
        byte[] key = web4jProperties.getSession().getSecret().getBytes(StandardCharsets.UTF_8);
        if (key.length < 16)
            throw new IllegalStateException("demo.session.secret 至少 16 字节，实际 " + key.length);
        return new Web4jAuthenticator(sessionStore, key);
    }
}
