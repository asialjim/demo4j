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

import com.asialjim.demo4j.usercenter.po.UserEntity;
import com.asialjim.demo4j.usercenter.service.UserService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 用户管理接口 —— 三个库的整合效果在这里最直观。
 *
 * <p>返回的 JSON 里敏感字段全是 {@code _mask} 信封：
 * 前端拿第六段展示，原样回传后端解密。
 */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    /** 按 id 查：走两级缓存 */
    @GetMapping("/{id}")
    public UserEntity findById(@PathVariable Long id) {
        return userService.findById(id);
    }

    /** 列表：只走中央缓存 */
    @GetMapping
    public List<UserEntity> findAll() {
        return userService.findAll();
    }

    @PostMapping
    public Long create(@RequestBody UserEntity user) {
        return userService.create(user);
    }

    /**
     * 更新。
     *
     * <p>请求体里的敏感字段可能是三种形态，{@code SensitiveDeserializer} 都认：
     * <ul>
     *   <li>{@code _mask|...} 信封 → 解密还原（前端没改这个字段）</li>
     *   <li>明文 → 原样接收（前端改过）</li>
     *   <li>掩码 → 按 {@code @Masked} 策略处理（默认置空）</li>
     * </ul>
     */
    @PutMapping("/{id}")
    public void update(@PathVariable Long id, @RequestBody UserEntity user) {
        user.setId(id);
        userService.update(user);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id) {
        userService.delete(id);
    }
}
