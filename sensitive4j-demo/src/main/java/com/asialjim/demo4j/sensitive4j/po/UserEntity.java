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
package com.asialjim.demo4j.sensitive4j.po;

import com.asialjim.sensitive4j.annotation.Sensitive;
import com.asialjim.sensitive4j.mask.SensitiveType;
import com.asialjim.sensitive4j.mybatis.StoreEncrypt;

/**
 * 用户实体。
 *
 * <h2>两个注解各管一层</h2>
 *
 * <table border="1">
 *   <caption>同一个字段的两个注解</caption>
 *   <tr><th>注解</th><th>作用</th><th>产物</th></tr>
 *   <tr><td>{@code @StoreEncrypt}</td><td>落库前加密</td><td>{@code _st:} 密文</td></tr>
 *   <tr><td>{@code @Sensitive}</td><td>序列化时打码</td><td>{@code _mask} 信封</td></tr>
 * </table>
 *
 * <p>两个可以同时标在同一个字段上：写库加密，读出来解密成明文，
 * 序列化时再包装成信封给前端。
 *
 * @author <a href="mailto:asialjim@hotmail.com">Asial Jim</a>
 */
public class UserEntity {

    /**
     * 主键。
     */
    private Long id;

    /**
     * 姓名：加密 + 盲索引，支持模糊查询。
     *
     * <p>{@code searchable = true} 时加密器会把明文切成二元组写进 {@code nameIdx}。
     */
    @Sensitive(SensitiveType.ChineseName)
    @StoreEncrypt(searchable = true)
    private String name;

    /**
     * 姓名盲索引列。
     */
    private String nameIdx;

    /**
     * 手机号：加密，支持等值查询。
     */
    @Sensitive(SensitiveType.ChineseMobilePhone)
    @StoreEncrypt
    private String mobile;

    /**
     * 身份证号：加密，不支持查询。
     */
    @Sensitive(SensitiveType.ChineseCitizenIdCard)
    @StoreEncrypt
    private String idCard;

    /**
     * 银行卡号：加密 + 盲索引。
     */
    @Sensitive(SensitiveType.BankCard)
    @StoreEncrypt(searchable = true, blindIndexField = "bankCardIdx")
    private String bankCard;

    /**
     * 银行卡盲索引列。
     */
    private String bankCardIdx;

    /**
     * 昵称：不敏感，明文存储。
     */
    private String nickname;

    public Long getId() {
        return this.id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return this.name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getNameIdx() {
        return this.nameIdx;
    }

    public void setNameIdx(String nameIdx) {
        this.nameIdx = nameIdx;
    }

    public String getMobile() {
        return this.mobile;
    }

    public void setMobile(String mobile) {
        this.mobile = mobile;
    }

    public String getIdCard() {
        return this.idCard;
    }

    public void setIdCard(String idCard) {
        this.idCard = idCard;
    }

    public String getBankCard() {
        return this.bankCard;
    }

    public void setBankCard(String bankCard) {
        this.bankCard = bankCard;
    }

    public String getBankCardIdx() {
        return this.bankCardIdx;
    }

    public void setBankCardIdx(String bankCardIdx) {
        this.bankCardIdx = bankCardIdx;
    }

    public String getNickname() {
        return this.nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }
}
