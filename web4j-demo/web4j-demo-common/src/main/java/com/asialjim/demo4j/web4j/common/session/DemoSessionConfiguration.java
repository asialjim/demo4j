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
package com.asialjim.demo4j.web4j.common.session;

import com.asialjim.web4j.session.SessionStore;
import com.asialjim.web4j.session.Web4jSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;

/**
 * 三个 web demo 共用的会话存储装配。
 *
 * <p>web4j 刻意不提供 {@link SessionStore} 的实现——"会话存哪"是部署决定。
 * 这里用 Redis，因为三个 demo 可以共享同一台实例（{@code 127.0.0.1:6379}），
 * 也能顺便验证"多副本共享会话"这个真实需求。
 *
 * @author <a href="mailto:asialjim@hotmail.com">Asial Jim</a>
 */
@Configuration(proxyBeanMethods = false)
public class DemoSessionConfiguration {

    /**
     * 会话存储。
     *
     * @param redisTemplate Redis 客户端
     * @param ttl           会话有效期
     * @return 存储
     */
    @Bean
    @ConditionalOnMissingBean
    public SessionStore<Web4jSession> sessionStore(
            StringRedisTemplate redisTemplate,
            @Value("${demo.session.ttl:PT30M}") Duration ttl) {

        return new RedisSessionStore(redisTemplate, ttl);
    }
}
