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
package com.asialjim.demo4j.usercenter.cache;

import com.asialjim.cache4j.strategy.CacheBlock;
import com.asialjim.cache4j.strategy.LocalStrategy;

/**
 * 缓存块声明 —— 用枚举把命名空间固定下来。
 *
 * <p>为什么用枚举：拼错 {@code cacheNames} 是最常见的错误，而且 {@code @Cacheable} 的
 * 字符串参数编译器检查不到。枚举让"有哪些缓存块"一目了然，引用也有编译检查。
 */
public enum UserCache implements CacheBlock {

    /**
     * 用户详情：按 id 单条查。
     *
     * <p>用 {@code DYNAMIC}——实际系统里用户访问是长尾分布，
     * 只有少数活跃用户会被反复查，全量进本地不划算。
     */
    USER_DETAIL("uc:user:detail", "用户详情", LocalStrategy.STATIC),

    /** 用户列表：全量查，返回集合。不进本地——集合太大且变化频繁 */
    USER_LIST("uc:user:list", "用户列表", LocalStrategy.NONE);

    /*
     * 为什么还要单独定义 String 常量：
     * Spring 的 @Cacheable(cacheNames = ...) 要求编译期常量，而枚举的 getNamespace()
     * 是运行期方法调用，写不进注解。
     *
     * 注意这里不能写成 USER_DETAIL(DETAIL, ...)——枚举构造器不允许前向引用后面定义的
     * 静态字段。所以上面的枚举常量用字面量，下面的常量也用字面量，改 namespace 时两处都要改。
     */

    /** 与 {@link #USER_DETAIL} 的 namespace 保持一致 */
    public static final String DETAIL = "uc:user:detail";

    /** 与 {@link #USER_LIST} 的 namespace 保持一致 */
    public static final String LIST = "uc:user:list";

    private final String namespace;
    private final String description;
    private final LocalStrategy localStrategy;

    UserCache(String namespace, String description, LocalStrategy localStrategy) {
        this.namespace = namespace;
        this.description = description;
        this.localStrategy = localStrategy;
    }

    @Override
    public String getNamespace() { return namespace; }

    @Override
    public LocalStrategy getLocalStrategy() { return localStrategy; }

    @Override
    public String getDescription() { return description; }
}
