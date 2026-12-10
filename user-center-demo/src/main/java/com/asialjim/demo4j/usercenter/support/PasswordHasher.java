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

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 密码哈希。
 *
 * <p><b>demo 用 SHA-256，生产必须换 bcrypt / argon2 / scrypt。</b>
 * 裸 SHA-256 没有盐、不可调慢，面对彩虹表和 GPU 暴力破解毫无抵抗力。
 * 这里用它唯一的原因是零依赖、输出可复现（README 能直接写出哈希值）。
 */
public final class PasswordHasher {

    private PasswordHasher() {
    }

    /** 返回小写十六进制摘要。 */
    public static String hash(String raw) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("JVM 必须支持 SHA-256", e);
        }
    }

    /** 比对明文与已存的哈希。 */
    public static boolean matches(String raw, String storedHash) {
        return raw != null && storedHash != null && hash(raw).equals(storedHash);
    }
}
