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
package com.asialjim.demo4j.web4j.common.web;

import com.asialjim.standard4j.result.PageMeta;
import com.asialjim.standard4j.result.Result;
import com.asialjim.web4j.annotation.IgnoreWrapResult;
import com.asialjim.web4j.page.PageQuery;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 分页与响应包装的验证。
 *
 * @author <a href="mailto:asialjim@hotmail.com">Asial Jim</a>
 */
@RestController
@RequestMapping("/demo/page")
public class DemoPageController {

    /**
     * 分页查询。
     *
     * <p><b>分页信息显式声明在返回类型里</b>——{@code Result<List<String>>} 自己带
     * {@code page}，而不是让框架从 {@code List} 猜。web4j 不自动包装分页，
     * 因为"是不是分页"只有业务知道。
     *
     * @param page 页码
     * @param size 每页条数
     * @return 分页结果
     */
    @GetMapping("/items")
    public PagedItems items(@RequestParam(defaultValue = "1") Integer page,
                            @RequestParam(defaultValue = "10") Integer size) {

        PageQuery query = PageQuery.of(page, size);
        PageMeta meta = query.toMeta(37);

        List<String> records = java.util.stream.IntStream
                .range(query.offset(), Math.min(query.offset() + size, 37))
                .mapToObj(i -> "item-" + i)
                .toList();

        return new PagedItems(records, meta);
    }

    /**
     * 不包装的接口，验证 {@code @IgnoreWrapResult}。
     *
     * @return 原始字符串
     */
    @IgnoreWrapResult
    @GetMapping("/raw")
    public String raw() {
        return "raw-string";
    }

    /**
     * 分页查询响应。
     *
     * <p>{@code Result<List<String>>} 里没有 {@code page} 字段——分页元数据由
     * 这个外层的 record 承载。web4j 的 {@code Result} 只表达"成功还是失败"，
     * 分页是业务语义，不该塞进去。
     *
     * @param records 当前页数据
     * @param page    分页元数据
     */
    public record PagedItems(List<String> records, PageMeta page) {

        /**
         * 转成统一响应。
         *
         * @return 成功结果
         */
        public Result<PagedItems> toResult() {
            return Result.ok(this);
        }
    }
}
