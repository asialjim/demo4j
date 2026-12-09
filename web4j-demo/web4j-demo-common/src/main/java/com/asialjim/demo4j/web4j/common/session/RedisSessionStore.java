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

import com.asialjim.util4j.jackson.JacksonUtil;
import com.asialjim.web4j.session.SessionStore;
import com.asialjim.web4j.session.Web4jSession;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Redis 版会话存储。
 *
 * <p>这是 web4j 的 <b>参考实现</b>——库本身不提供 {@link SessionStore} 的实现，
 * 因为"会话存哪"是部署决定。这里的形态适合大部分场景：会话本身一个 key，
 * "用户 → 会话集合"一个 Set，两者 TTL 一致。
 *
 * <pre>
 * web4j:session:{sessionId}          → Web4jSession 的 JSON
 * web4j:user:sessions:{userid}       → Set&lt;sessionId&gt;
 * </pre>
 *
 * <p><b>为什么用 String 存 JSON 而不是 Hash</b>：{@code Web4jSession} 的字段会演进
 * （加渠道、加标签），Hash 的 field 是写死的，加字段要迁移；JSON 加字段只是多一个键，
 * 旧数据反序列化后新字段为 {@code null}，不需要迁移。
 *
 * <p><b>为什么 TTL 由 {@link #ttl()} 决定而不是每次 {@code put} 重置</b>：
 * {@code put} 就是续期操作（{@code Web4jAuthenticator} 认证成功后会调它），
 * 所以这里每次都刷新 TTL 是对的。但索引 Set 不跟着刷——它的生命周期由成员决定，
 * 清理靠 {@link #remove} 和 {@link #removeUserSessions}。
 *
 * @author <a href="mailto:asialjim@hotmail.com">Asial Jim</a>
 */
public class RedisSessionStore implements SessionStore<Web4jSession> {

    /**
     * 会话 key 前缀。
     */
    private static final String SESSION_PREFIX = "web4j:session:";

    /**
     * 用户会话索引 key 前缀。
     */
    private static final String USER_SESSIONS_PREFIX = "web4j:user:sessions:";

    /**
     * 索引的兜底 TTL。
     *
     * <p>比会话本身长，避免"会话还在、索引已经过期"导致登出清理漏掉某些会话。
     */
    private static final Duration INDEX_TTL = Duration.ofDays(7);

    private final StringRedisTemplate redisTemplate;

    private final Duration ttl;

    /**
     * @param redisTemplate Redis 客户端
     * @param ttl           会话有效期
     */
    public RedisSessionStore(StringRedisTemplate redisTemplate, Duration ttl) {
        this.redisTemplate = Objects.requireNonNull(redisTemplate, "redisTemplate 不能为空");
        this.ttl = Objects.requireNonNull(ttl, "ttl 不能为空");
    }

    @Override
    public Duration ttl() {
        return this.ttl;
    }

    @Override
    public Web4jSession put(Web4jSession session) {
        if (Objects.isNull(session) || Objects.isNull(session.getId()))
            return session;

        this.redisTemplate.opsForValue().set(
                SESSION_PREFIX + session.getId(),
                JacksonUtil.defaultInstance().toStr(session),
                this.ttl);

        return session;
    }

    @Override
    public Web4jSession get(String sessionId) {
        if (Objects.isNull(sessionId))
            return null;

        String json = this.redisTemplate.opsForValue().get(SESSION_PREFIX + sessionId);
        if (Objects.isNull(json))
            return null;

        return JacksonUtil.defaultInstance().toBean(json, Web4jSession.class);
    }

    @Override
    public void remove(String sessionId) {
        if (Objects.isNull(sessionId))
            return;

        this.redisTemplate.delete(SESSION_PREFIX + sessionId);
    }

    @Override
    public Set<String> putUserSessions(String userid, Set<String> sessionIds) {
        if (Objects.isNull(userid))
            return sessionIds;

        String key = USER_SESSIONS_PREFIX + userid;
        this.redisTemplate.delete(key);

        Set<String> ids = Objects.isNull(sessionIds) ? Collections.emptySet() : sessionIds;
        if (ids.isEmpty())
            return ids;

        this.redisTemplate.opsForSet().add(key, ids.toArray(String[]::new));
        this.redisTemplate.expire(key, INDEX_TTL);

        return new LinkedHashSet<>(ids);
    }

    @Override
    public Set<String> getUserSessions(String userid) {
        if (Objects.isNull(userid))
            return null;

        Set<String> members = this.redisTemplate.opsForSet().members(USER_SESSIONS_PREFIX + userid);
        if (Objects.isNull(members) || members.isEmpty())
            return null;

        return new LinkedHashSet<>(members);
    }

    @Override
    public void removeUserSessions(String userid) {
        if (Objects.isNull(userid))
            return;

        this.redisTemplate.delete(USER_SESSIONS_PREFIX + userid);
    }
}
