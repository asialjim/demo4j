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
package com.asialjim.demo4j.usercenter.po;

import com.asialjim.sensitive4j.annotation.Sensitive;
import com.asialjim.sensitive4j.mask.SensitiveType;
import com.asialjim.sensitive4j.mybatis.StoreEncrypt;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 用户实体 —— 三层注解协作。
 *
 * <p>每个敏感字段都标了两个注解，各管一层：
 * <ul>
 *   <li>{@code @Sensitive}：接口 JSON 与日志 → {@code _mask} 信封（含掩码，可展示可还原）</li>
 *   <li>{@code @StoreEncrypt}：数据库 → {@code _st:} 纯密文（无掩码段）</li>
 * </ul>
 *
 * <p>中央缓存里存的是 {@code @Sensitive} 产出的 {@code _mask} 信封——因为它需要掩码段，
 * 而 {@code _st:} 是纯密文、没有掩码，不适合做展示型缓存。
 *
 * <p>必须实现 {@link Serializable}：本地缓存（Caffeine）持有对象引用，跨节点回填时要能序列化。
 */
public class UserEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    /** 登录名：不敏感，明文存储、明文缓存 */
    private String username;

    /**
     * 密码哈希。
     *
     * <p>用 {@code @JsonProperty(access = WRITE_ONLY)} 而不是 {@code @JsonIgnore}：
     * 前者只挡"读"（不出现在响应/缓存里），仍允许"写"（能从请求体接收）。
     * 密码不属于"脱敏"范畴（脱敏是部分展示），它是"完全不展示"。
     */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String password;

    /**
     * 姓名：接口/日志打掩码，数据库加密 + 盲索引（支持按姓名模糊查）。
     *
     * <p>{@code blindIndexField} 指向下面那个 {@code nameIdx} 字段——
     * 拦截器加密 {@code name} 的同时，会把分词后的 token 写进 {@code nameIdx}，
     * 二者一起落库。不指定的话 name_idx 列永远是 NULL。
     */
    @Sensitive(SensitiveType.ChineseName)
    @StoreEncrypt(searchable = true, blindIndexField = "nameIdx")
    private String name;

    /** 盲索引列：不是业务字段，由拦截器写入，永远不返回给前端 */
    @JsonIgnore
    private String nameIdx;

    /** 手机号：接口/日志打掩码，数据库加密（等值查询走确定性加密） */
    @Sensitive(SensitiveType.ChineseMobilePhone)
    @StoreEncrypt
    private String mobile;

    /** 身份证号：同上 */
    @Sensitive(SensitiveType.ChineseCitizenIdCard)
    @StoreEncrypt
    private String idCard;

    /** 邮箱：接口/日志打掩码，数据库加密 */
    @Sensitive(SensitiveType.EMail)
    @StoreEncrypt
    private String email;

    /** 昵称：不敏感，明文 */
    private String nickname;

    /** 角色，逗号分隔 */
    private String roles;

    private Boolean enabled;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    // getter / setter 略（见源码）
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getNameIdx() { return nameIdx; }
    public void setNameIdx(String nameIdx) { this.nameIdx = nameIdx; }
    public String getMobile() { return mobile; }
    public void setMobile(String mobile) { this.mobile = mobile; }
    public String getIdCard() { return idCard; }
    public void setIdCard(String idCard) { this.idCard = idCard; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getNickname() { return nickname; }
    public void setNickname(String nickname) { this.nickname = nickname; }
    public String getRoles() { return roles; }
    public void setRoles(String roles) { this.roles = roles; }
    public Boolean getEnabled() { return enabled; }
    public void setEnabled(Boolean enabled) { this.enabled = enabled; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
