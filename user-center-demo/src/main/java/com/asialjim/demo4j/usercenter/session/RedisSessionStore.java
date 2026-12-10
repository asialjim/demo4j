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
package com.asialjim.demo4j.usercenter.session;

import com.asialjim.web4j.session.SessionStore;
import com.asialjim.web4j.session.Web4jSession;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * {@link SessionStore} 的 Redis 实现。
 *
 * <p>{@code web4j} 只定义契约，不提供实现——会话存哪是部署决策：
 * Redis（多实例共享）、数据库（审计要求）、本地 Map（单机开发）、两级（高频读）。
 * 这个 demo 用 Redis。
 *
 * <h2>键设计</h2>
 * <pre>
 *   uc:sess:{sessionId}     →  Web4jSession（TTL = 会话有效期）
 *   uc:user-sess:{userid}   →  Set&lt;sessionId&gt;（支持踢掉某用户全部会话）
 * </pre>
 *
 * <p>第二个键支持"改密码后强制重登"、"封号"这类需求。
 */
@Component
public class RedisSessionStore implements SessionStore<Web4jSession> {

    private static final String SESSION_KEY = "uc:sess:";
    private static final String USER_SESSIONS_KEY = "uc:user-sess:";

    private final RedisTemplate<String, Object> redis;
    private final Duration ttl;

    public RedisSessionStore(RedisTemplate<String, Object> redis) {
        this.redis = redis;
        this.ttl = Duration.ofMinutes(30);
    }

    @Override
    public Duration ttl() {
        return ttl;
    }

    @Override
    public Web4jSession put(Web4jSession session) {
        redis.opsForValue().set(SESSION_KEY + session.getId(), session, ttl);
        return session;
    }

    @Override
    public Web4jSession get(String sessionId) {
        Object raw = redis.opsForValue().get(SESSION_KEY + sessionId);
        return raw instanceof Web4jSession s ? s : null;
    }

    @Override
    public void remove(String sessionId) {
        redis.delete(SESSION_KEY + sessionId);
    }

    @Override
    public Set<String> putUserSessions(String userid, Set<String> sessionIds) {
        String key = USER_SESSIONS_KEY + userid;
        redis.delete(key);
        if (sessionIds != null && !sessionIds.isEmpty())
            redis.opsForSet().add(key, sessionIds.toArray(Object[]::new));
        redis.expire(key, ttl);
        return sessionIds == null ? Set.of() : sessionIds;
    }

    @Override
    public Set<String> getUserSessions(String userid) {
        Set<Object> members = redis.opsForSet().members(USER_SESSIONS_KEY + userid);
        if (members == null || members.isEmpty())
            return Collections.emptySet();

        Set<String> result = new LinkedHashSet<>();
        for (Object m : members)
            result.add(String.valueOf(m));
        return result;
    }

    @Override
    public void removeUserSessions(String userid) {
        Set<String> ids = getUserSessions(userid);
        if (!ids.isEmpty())
            redis.delete(ids.stream().map(id -> SESSION_KEY + id).toList());
        redis.delete(USER_SESSIONS_KEY + userid);
    }
}
