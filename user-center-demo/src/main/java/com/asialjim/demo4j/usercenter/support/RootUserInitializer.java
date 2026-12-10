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
package com.asialjim.demo4j.usercenter.support;

import com.asialjim.demo4j.usercenter.po.UserEntity;
import com.asialjim.demo4j.usercenter.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 启动时确保存在 root 账号 —— 幂等初始化。
 *
 * <h2>行为</h2>
 * <pre>
 *   root 已存在  →  什么都不做
 *   root 不存在  →  创建 root / root123，角色 ADMIN
 * </pre>
 *
 * <h2>为什么用 {@link ApplicationRunner} 而不是 SQL 脚本里的 INSERT</h2>
 *
 * <p>直接写 SQL 会绕过 MyBatis 拦截器，敏感字段以明文入库、盲索引为空。
 * 走 {@link UserService#create} 则经过完整链路：
 * <ul>
 *   <li>{@code @StoreEncrypt} → 数据库存 {@code _st:} 密文</li>
 *   <li>{@code searchable = true} → 同时写盲索引 token</li>
 *   <li>{@code @CacheEvict} → 列表缓存失效</li>
 * </ul>
 *
 * <p>而且"存在则跳过"这个判断需要读库，SQL 脚本做不了条件插入（MySQL 也没有
 * {@code INSERT IF NOT EXISTS}）。
 *
 * <h2>为什么 {@code schema.sql} 不再 TRUNCATE</h2>
 *
 * <p>如果每次启动都清空表，"root 已存在就跳过"这条分支永远不会命中——
 * 幂等逻辑形同虚设。所以 {@code schema.sql} 只建表，初始化交给这里。
 */
@Component
public class RootUserInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(RootUserInitializer.class);

    private static final String ROOT_USERNAME = "root";
    private static final String ROOT_PASSWORD = "root123";

    private final UserService userService;

    public RootUserInitializer(UserService userService) {
        this.userService = userService;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (userService.findByUsername(ROOT_USERNAME) != null) {
            log.debug("[init]-root-已存在跳过");
            return;
        }

        UserEntity root = new UserEntity();
        root.setUsername(ROOT_USERNAME);
        root.setPassword(PasswordHasher.hash(ROOT_PASSWORD));
        root.setName("超级管理员");
        root.setMobile("13800000000");
        root.setIdCard("110101199001011234");
        root.setEmail("root@example.com");
        root.setNickname("root");
        root.setRoles("ROOT,ADMIN,USER");
        root.setEnabled(Boolean.TRUE);

        userService.create(root);

        log.debug("[init]-root-已创建 id={}", root.getId());
    }
}
