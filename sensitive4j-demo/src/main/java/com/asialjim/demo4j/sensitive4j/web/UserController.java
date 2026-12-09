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
package com.asialjim.demo4j.sensitive4j.web;

import com.asialjim.demo4j.sensitive4j.po.UserEntity;
import com.asialjim.demo4j.sensitive4j.service.UserService;
import com.asialjim.sensitive4j.encrypt.EncryptionContext;
import com.asialjim.sensitive4j.mask.SensitiveHandler;
import com.asialjim.sensitive4j.mask.SensitiveType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.GeneralSecurityException;
import java.util.List;
import java.util.Map;

/**
 * REST 接口。
 *
 * <p>返回的 {@link UserEntity} 直接是实体——序列化时 {@code @Sensitive} 把它变成
 * {@code _mask} 信封。
 *
 * @author <a href="mailto:asialjim@hotmail.com">Asial Jim</a>
 */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    private final EncryptionContext encryptionContext;

    /**
     * @param userService       服务
     * @param encryptionContext 加密门面，用于演示解密
     */
    public UserController(UserService userService, EncryptionContext encryptionContext) {
        this.userService = userService;
        this.encryptionContext = encryptionContext;
    }

    /**
     * 列表。
     *
     * @return 用户列表
     */
    @GetMapping
    public List<UserEntity> list() {
        return this.userService.findAll();
    }

    /**
     * 详情。
     *
     * @param id 主键
     * @return 用户；不存在返回 404
     */
    @GetMapping("/{id}")
    public ResponseEntity<UserEntity> detail(@PathVariable("id") Long id) {
        UserEntity user = this.userService.findById(id);
        return user == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(user);
    }

    /**
     * 新增。
     *
     * @param user 用户
     * @return 主键
     */
    @PostMapping
    public Map<String, Long> create(@RequestBody UserEntity user) {
        return Map.of("id", this.userService.create(user));
    }

    /**
     * 更新。
     *
     * @param id   主键
     * @param user 用户
     * @return 影响行数
     */
    @PutMapping("/{id}")
    public Map<String, Integer> update(@PathVariable("id") Long id, @RequestBody UserEntity user) {
        user.setId(id);
        return Map.of("updated", this.userService.update(user));
    }

    /**
     * 删除。
     *
     * @param id 主键
     * @return 影响行数
     */
    @DeleteMapping("/{id}")
    public Map<String, Integer> delete(@PathVariable("id") Long id) {
        return Map.of("deleted", this.userService.delete(id));
    }

    /**
     * 模糊查询对照。
     *
     * <p>用明文查是 0 条，用盲索引 token 查才有结果。
     *
     * @param keyword 关键词
     * @return 对照结果
     */
    @GetMapping("/fuzzy-search")
    public UserService.FuzzySearchResult fuzzySearch(@RequestParam("keyword") String keyword) {
        return this.userService.fuzzySearch(keyword);
    }

    /**
     * 演示：密文信封能还原成原文。
     *
     * <p>这个接口的存在是为了证明"前端拿到的信封确实可以解出明文"——
     * 实际业务里不该在接口层暴露这个能力，它属于日志检索方。
     *
     * @param envelope {@code _mask} 信封
     * @return 明文与掩码
     * @throws GeneralSecurityException 解密失败
     */
    @PostMapping("/reveal")
    public Map<String, String> reveal(@RequestBody Map<String, String> envelope)
            throws GeneralSecurityException {

        String value = envelope.get("envelope");

        return Map.of(
                "plaintext", this.encryptionContext.decrypt(value),
                "mask", EncryptionContext.maskOf(value),
                "isEnvelope", String.valueOf(this.encryptionContext.isEncrypted(value)));
    }

    /**
     * 脱敏工具的在线演示。
     *
     * @param value 原始值
     * @param type  类型
     * @return 脱敏结果
     */
    @GetMapping("/mask-demo")
    public Map<String, String> maskDemo(@RequestParam("value") String value,
                                        @RequestParam("type") SensitiveType type) {

        return Map.of(
                "value", value,
                "type", type.name(),
                "masked", SensitiveHandler.mask(type, value));
    }
}
