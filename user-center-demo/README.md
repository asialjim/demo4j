# user-center-demo

> **大而全的整合示例**：`cache4j` 两层缓存 + `sensitive4j` 脱敏加密 + `web4j` 安全认证，一个应用里全部串起来。

这不是三个独立的 demo 拼在一起——三者共用同一条请求链路，每一层的输出都是下一层的输入。

---

## 一条请求穿过三个库

```text
HTTP 请求
  │
  ▼ web4j   Web4jAuthenticationFilter
  │         ① 从 x-web4j-token 头取令牌
  │         ② 验签 + 检查时效
  │         ③ SessionStore 加载会话（Redis）
  │         ④ 写进 SecurityContext 和 Web4jSessionContext
  │
  ▼ web4j   UserController
  │
  ▼ cache4j UserService.findById(id)   @Cacheable
  │         ├─ 本地缓存命中 → 明文对象（进程内，不走网络）
  │         ├─ 中央缓存命中 → Redis 里是 _mask 信封 → 反序列化解密 → 明文
  │         └─ 都未命中 → MyBatis 查询
  │
  ▼ sensitive4j  MyBatis StoreEncryptInterceptor
  │              ① _st: 密文 → 解密 → 明文
  │              ② 回填中央 + 本地缓存
  │
  ▼ sensitive4j  Jackson SensitiveModule
  │              明文 → _mask|MODERN|nonce|cipher|mac|138****5678
  │
  ▼ web4j   ResponseAdvice
  │         包成 Result<T>
  │
  ▼ HTTP 响应
```

---

## 核心：三层各存什么

这是整个 demo 最值得看的部分。

| 位置 | 敏感字段形态 | 为什么 |
|---|---|---|
| **MySQL** | `_st:AQHn_mc5ktnmQyVi_PqRi4p...` | 纯密文。存储侧不需要展示，也就不需要掩码段 |
| **Redis（中央缓存）** | `_mask\\|MODERN\\|...\\|138****5678` | 信封含掩码。缓存是为了**快速展示**，需要掩码段 |
| **本地缓存** | 明文 `UserEntity` 对象 | 进程内、不经网络，安全 |
| **接口响应** | `_mask\\|MODERN\\|...\\|138****5678` | 前端取第六段展示，原样回传后端解密 |
| **日志** | `_mask\\|MODERN\\|...\\|138****5678` | 日志平台存但不持有密钥，解不开 |

### 为什么中央缓存用 `_mask` 而不是 `_st:`

`_st:` 是纯密文，**没有掩码段**。它适合数据库（存储侧不需要展示），但不适合缓存——缓存的作用是"让下一次读变快"，读出来的东西不该还要再走一趟解密才能用。

`_mask` 信封同时带密文和掩码：反序列化时解密还原成明文对象，直接可用；即使被 dump，攻击者看到的也只是 `138****5678`。

### 怎么做到的

`cache4j` 把 Redis 值的编码交给 `RedisTemplate.getValueSerializer()`，所以"存明文还是存密文"完全由这个序列化器决定：

```java
GenericJacksonJsonRedisSerializer valueSerializer =
        GenericJacksonJsonRedisSerializer.builder()
                .customize(b -> b
                        .addModule(new SensitiveModule(encryptionContext))   // ← 关键
                        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES))
                .enableUnsafeDefaultTyping()
                .build();
```

带上 `SensitiveModule` 之后：

- **写**：`@Sensitive` 字段序列化成 `_mask` 信封，未标注的字段仍是明文
- **读**：`SensitiveDeserializer` 识别信封并解密，还原成明文对象

所以 Redis 里长这样：

```json
{
  "@class": "com.asialjim.demo4j.usercenter.po.UserEntity",
  "name":     "_mask|MODERN|xgxQ9_LNT53hh0Xn|pJr5DyQMFQDS|D1GMfkX9Zebt...|张*丰",
  "mobile":   "_mask|MODERN|h0nh5rPgO5gEudwh|8g7fJSXc0k4G_yQ|LpOBGfRT...|138****5678",
  "nickname": "三丰",
  "username": "zhangsan"
}
```

`nickname` / `username` 没标 `@Sensitive`，所以是明文；`password` 标了 `WRITE_ONLY`，缓存和响应里都不出现。

---

## 前置条件

| | 版本 | 说明 |
|---|---|---|
| JDK | 17+ | |
| MySQL | 8+ | `127.0.0.1:3306`，账号 `test` / `password`，库 `test` |
| Redis | 6+ | `127.0.0.1:6379`，无密码 |

表在 `src/main/resources/db/schema.sql`，首次启动自动建。

---

## 启动

先装依赖的三个库：

```bash
cd ../../web4j       && mvn install -DskipTests
cd ../../cache4j     && mvn install -DskipTests
cd ../../sensitive4j && mvn install -DskipTests
```

然后：

```bash
mvn clean package -DskipTests
java -jar target/user-center-demo-1.0.0-SNAPSHOT.jar
```

端口 **8084**。

---

## 走一遍

### ① 初始账号

应用启动时自动创建，**幂等**：

```text
用户名  root
密码    root123
角色    ROOT,ADMIN,USER
```

```text
root 已存在  →  什么都不做
root 不存在  →  通过 UserService.create 创建（走完整加密链路）
```

实测：

```text
第 1 次启动   [init]-root-已创建 id=1       用户数 1
第 2 次启动   [init]-root-已存在跳过          用户数 1
第 3 次启动   [init]-root-已存在跳过          用户数 1
删掉 root 后  [init]-root-已创建 id=2
```

### 为什么不用 SQL 脚本插初始数据

两个原因：

**① 会绕过加密链路。** 直接 `INSERT` 的敏感字段是明文、盲索引是 NULL。走 `UserService.create` 则经过 `StoreEncryptInterceptor`——数据库里是 `_st:` 密文，`name_idx` 有 token。

验证：

```sql
mysql> SELECT username, LEFT(mobile,16) FROM uc_user;
root    _st:AQGDhD5VG8o8        ← 密文，不是明文
```

**② SQL 做不了条件插入。** MySQL 没有 `INSERT IF NOT EXISTS`，要幂等得写存储过程。Java 里一句 `findByUsername()` 就够。

实现见 `support/RootUserInitializer.java`。

### 数据不会每次重置

`schema.sql` **只建表，不 TRUNCATE、不 INSERT**——否则"root 已存在就跳过"永远不会命中，幂等逻辑形同虚设。

想彻底重来：

```bash
mysql -h127.0.0.1 -utest -ppassword test -e "DROP TABLE uc_user, cache_strategy;"
# 然后重启应用
```

### 密码哈希

```text
SHA-256("root123") = e14cb9e5c0eeee0e...
```

demo 用裸 SHA-256——零依赖、输出可复现。**生产必须换 bcrypt / argon2**：无盐、不可调慢，面对彩虹表和 GPU 暴力破解毫无抵抗力。

改初始密码：改 `RootUserInitializer` 里的 `ROOT_PASSWORD` 常量。

### ② 登录拿令牌

```bash
curl -s -X POST http://localhost:8084/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123"}'
```

前端页面 <http://localhost:8084/> 的登录框已经预填了 `admin` / `admin123`。

```json
{
  "success": true,
  "data": {
    "token": "dDpFUTBfMFNlZ3NMZFZSWmFr...",
    "csrf":  "YzpFUTBfMFNlZ3NM..."
  }
}
```

| 令牌 | 放哪 | 什么时候需要 |
|---|---|---|
| `token` | 请求头 `x-web4j-token` | 所有请求 |
| `csrf` | 请求头 `x-web4j-csrf` | **只有写操作**（POST/PUT/DELETE） |

### ③ 创建用户（走完整链路）

```bash
TOKEN=<上一步的 token>
CSRF=<上一步的 csrf>

curl -s -X POST http://localhost:8084/api/users \
  -H "x-web4j-token: $TOKEN" -H "x-web4j-csrf: $CSRF" \
  -H 'Content-Type: application/json' \
  -d '{"username":"zhangsan","password":"<sha256>","name":"张三丰",
       "mobile":"13812345678","idCard":"110101199001011234",
       "email":"zhangsan@example.com","nickname":"三丰","roles":"USER","enabled":true}'
```

### ④ 验证三层存储

**接口响应** —— 敏感字段是 `_mask` 信封：

```bash
curl -s -H "x-web4j-token: $TOKEN" http://localhost:8084/api/users/2
```

```json
{
  "data": {
    "name":     "_mask|MODERN|tlOfxHrxob-NNKSa|...|张*丰",
    "mobile":   "_mask|MODERN|ZT4Q6PBVjfL7uzT0|...|138****5678",
    "idCard":   "_mask|MODERN|u4gOWCn3q0TOImMH|...|110101********1234",
    "nickname": "三丰"
  }
}
```

**MySQL** —— 纯密文 + 盲索引 token：

```bash
mysql -h127.0.0.1 -utest -ppassword test -e "SELECT name, mobile, name_idx FROM uc_user WHERE id=2\G"
```

```text
    name: _st:AQG7JMNVRo9T8PGsQMl29I72UTIawXYcbMDg
  mobile: _st:AQHn_mc5ktnmQyVi_PqRi4pPOfa3K2TN1Fn_vPM
name_idx:  HSS34vZz 2-zEcf2d
```

**Redis** —— `_mask` 信封：

```bash
redis-cli --no-raw GET 'C4J-L2:uc:user:detail:#{017CB}:2'
```

```json
{"@class":"...UserEntity",
 "name":"_mask|MODERN|-ImcTzcAZsDBVOLM|...|张*丰",
 "mobile":"_mask|MODERN|qlB0dpHcKkK74Piz|...|138****5678",
 "nickname":"三丰"}
```

### ⑤ 验证缓存命中

```bash
# 连查三次
for i in 1 2 3; do curl -s -H "x-web4j-token: $TOKEN" http://localhost:8084/api/users/2 > /dev/null; done

# Service 层日志应该没有新增——都命中本地缓存了
grep '\[user\]-查询-id=2' <应用日志>
```

### ⑥ 验证缓存失效

```bash
curl -s -X PUT http://localhost:8084/api/users/2 \
  -H "x-web4j-token: $TOKEN" -H "x-web4j-csrf: $CSRF" \
  -H 'Content-Type: application/json' \
  -d '{"name":"张三丰","mobile":"13900001111","idCard":"110101199001011234",
       "email":"zhangsan@example.com","nickname":"三丰改","roles":"USER","enabled":true}'

# 再查，应该是新值
curl -s -H "x-web4j-token: $TOKEN" http://localhost:8084/api/users/2
# → "mobile":"_mask|...|139****1111", "nickname":"三丰改"
```

---

## 更新的三种入参

`PUT /api/users/{id}` 的请求体里，敏感字段可以是三种形态——`SensitiveDeserializer` 都认：

| 前端传的 | 后端行为 |
|---|---|
| `_mask\\|MODERN\\|...` 信封 | 解密还原（前端没改这个字段） |
| `13900001111` 明文 | 原样接收（前端改过） |
| `138****5678` 掩码 | 按 `@Masked` 策略：`NULL`（默认置空）/ `REJECT`（抛错）/ `KEEP` |

所以前端**不需要**任何"改没改"的判断——把整个 `user` 对象发回来就行。

---

## 缓存策略仓库

缓存参数（TTL、对账间隔、热度阈值……）存在数据库的 `cache_strategy` 表里，**改参数不用发版**。

### 为什么需要

不提供 `CacheStrategyDataSource` 时，`cache4j` 用默认实现，日志里会出现：

```text
WARN [Cache4jSpring装配]-缓存策略注册-未提供缓存策略仓库数据源
```

这时策略只能来自 `CacheBlock` 枚举里硬编码的 `LocalStrategy`——想调 TTL 就得改代码重新发版。

换成 `DatabaseCacheStrategyDataSource` 后：

```sql
-- 用户详情的中央 TTL 从默认改成 100 秒
UPDATE cache_strategy SET central_ttl = 100, version = 2 WHERE namespace = 'uc:user:detail';
```

重启后生效（策略在启动时读取并缓存）。

### 表结构

39 列，与 `CacheStrategyProperty` 的字段一一对应（驼峰转下划线）：

| 分组 | 列 |
|---|---|
| 缓存生命 | `namespace` / `description` / `version` / `local_strategy` |
| 本地容量 | `local_max_size` / `local_ttl` / `local_null_ttl_divisor` |
| 版本对账 | `version_check_interval` / `version_jitter` / `reconcile_batch_size` / … |
| 热 key 判定 | `hot_threshold_qps` / `cool_qps` / `hot_window` / `sketch_depth` / … |
| 全局协调 | `global_window` / `global_hot_qps` / `global_demote_windows` / … |
| 中央 | `central_ttl` / `central_null_ttl` / `central_ttl_jitter` / `fail_open` |
| 运维 | `enabled` / `updated_at` |

### 缺失值怎么处理

库里**只需填要调的字段**，读取时先取 `CacheBlockTranslator` 翻译出的默认策略，再用非 null 值覆盖：

```text
表里没这个 namespace  → 完全用默认
enabled = 0          → 完全用默认
某列是 NULL          → 该字段用默认
```

这样加新列时不需要回填历史数据。

### 实测

```text
库里 central_ttl = 777  →  Redis TTL = 809 秒  （777 × 1.04，抖动 4%）
库里 central_ttl = 100  →  Redis TTL = 108 秒  （重启后生效）
```

### 与官方 demo 的差异

| | `cache4j-demo` | 本工程 |
|---|---|---|
| ORM | MyBatis-Flex | 原生 MyBatis（与用户表共用） |
| 实体 | 42 字段 POJO + MapStruct 转换 | `Map<String,Object>` + 集中转换 |
| 策略表 | 有 | 有（同样 39 列） |

用 `Map` 而不是 POJO 是为了省掉一个巨大的实体类——列名和字段名一一对应，转换逻辑集中在 `DatabaseCacheStrategyDataSource` 一处。代价是失去编译期检查，这是刻意的取舍。

---

## 前端页面

启动后打开 <http://localhost:8084/>，四个区块对应四件事：

| 区块 | 干什么 | 用到什么 |
|---|---|---|
| ① 登录 | 拿到 `token` / `csrf`，写进 Cookie | `web4j` SessionToken |
| ② 用户列表 | 表格展示掩码，输入框可直接改 | `sensitive4j-js` 的 `mask()` |
| ③ 缓存观察 | 连查 5 次，看耗时变化 | `cache4j` 两层缓存 |
| ④ 原始报文 | 看实际返回的 JSON | — |

### 前端只做两件事

```js
// 渲染：信封 → 掩码（第六段）
input.value = mask(user.mobile);

// 绑定：用户输入直接写回
input.addEventListener('input', () => {
  user.mobile = input.value;        // 信封被明文覆盖
});
```

保存时整个 `user` 发回去——**没改的字段还是信封，改过的是明文，后端两种都收**。不需要任何"改没改"的判断。

### 凭据走 Cookie

配置里是 `source: cookie`，所以登录后 `x-web4j-token` / `x-web4j-csrf` 自动写进 Cookie，后续请求浏览器自动携带。

代价是 CSRF 风险——所以写操作必须同时带 `csrf`。这也是为什么 `web4j` 用双令牌：`token` 证明"已登录"，`csrf` 证明"请求来自我的页面"。

### 实测的缓存效果

```text
第 1 次: 83 ms    ← 穿透到数据库（还要解密 _st:）
第 2 次: 47 ms    ← 命中中央缓存（Redis 取 _mask 信封 → 解密）
第 3 次: 23 ms    ← 命中本地缓存
第 4 次: 23 ms
第 5 次: 20 ms
```

---

## API 文档（smart-doc）

从 Javadoc + Spring 注解生成，**代码上不加任何文档注解**。

### 用法

```bash
mvn smart-doc:html       # → target/smart-doc/debug-all.html（可发请求的调试页）
mvn smart-doc:openapi    # → target/smart-doc/openapi.json（导入 Postman / Apifox）
mvn smart-doc:markdown   # → target/smart-doc/AllInOne-*.md
```

`mvn package` 时会有一步 `copy-resources` 把产物拷进 `static/smart-doc/`，所以应用起来后直接访问：

```text
http://localhost:8084/smart-doc/debug-all.html
http://localhost:8084/smart-doc/openapi.json
```

页面右上角的「API 文档」按钮也是打开它。

### 配置

`src/main/resources/smart-doc.json`：

```json
{
  "serverUrl": "http://localhost:8084",
  "outPath": "target/smart-doc",
  "createDebugPage": true,
  "packageFilters": "com.asialjim.demo4j.usercenter.web.*",
  "requestHeaders": [ ... 两个令牌头 ... ],
  "responseBodyAdvice": {
    "className": "com.asialjim.standard4j.result.Result"
  }
}
```

**`responseBodyAdvice` 这一项是关键**：`web4j` 的 `ResponseAdvice` 会把所有返回值包成 `Result<T>`，代码里看不到这层包装。告诉 smart-doc 这个类，生成的文档才会显示真实的响应结构。

### 文档里能看到什么

```text
GET    /api/public/hello      免认证接口
POST   /api/auth/login        登录，返回 {token, csrf}
POST   /api/auth/logout       登出（清会话 + 重定向到 /）
GET    /api/auth/me           当前用户
GET    /api/users             列表
GET    /api/users/{id}        详情（走缓存）
POST   /api/users             新增
PUT    /api/users/{id}        更新
DELETE /api/users/{id}        删除
```

`smart-doc` 从 `@RestController` + `@GetMapping` 等注解和 Javadoc 里提取，所以**注释写得好，文档就好**。

### 生成物不进 git

`static/smart-doc/` 在 `static/.gitignore` 里——它是构建产物，每次 `mvn package` 重新生成。

---

## 接口

| 方法 | 路径 | 认证 | CSRF |
|---|---|---|---|
| GET | `/api/public/hello` | 否 | 否 |
| POST | `/api/auth/login` | 否 | 否 |
| POST | `/api/auth/logout` | 是 | 是 |
| GET | `/api/auth/me` | 是 | 否 |
| GET | `/api/users/{id}` | 是 | 否 |
| GET | `/api/users` | 是 | 否 |
| POST | `/api/users` | 是 | 是 |
| PUT | `/api/users/{id}` | 是 | 是 |
| DELETE | `/api/users/{id}` | 是 | 是 |

---

## 代码导读

```text
src/main/java/com/asialjim/demo4j/usercenter/
├── UserCenterApplication.java      @EnableCaching + @EnableCache4j
├── cache/UserCache.java            缓存块声明（枚举）
├── config/
│   ├── RedisConfig.java            ★ 关键：带 SensitiveModule 的 RedisSerializer
│   ├── MyBatisConfig.java          手工装配 + 挂 StoreEncryptInterceptor
│   └── SessionConfig.java          Web4jAuthenticator
├── session/RedisSessionStore.java  SessionStore 的 Redis 实现
├── po/UserEntity.java              三层注解协作的实体
├── mapper/UserMapper.java          SQL 完全不感知加密
├── service/UserService.java        @Cacheable + @CacheEvict
└── web/
    ├── AuthController.java         登录/登出/me
    ├── UserController.java         CRUD
    └── PublicController.java       免认证接口
```

**三个文件值得重点看**：

1. `RedisConfig` —— 中央缓存的明文/密文由它决定
2. `UserEntity` —— `@Sensitive` 管接口和缓存，`@StoreEncrypt` 管数据库
3. `UserService` —— `@Cacheable` 的 `unless` 与 `sync` 互斥，这里绕开了

---

## 踩过的坑

这个 demo 集成过程中遇到的真实问题，都写进了代码注释：

| 问题 | 现象 | 解法 |
|---|---|---|
| `web4j` starter 自带 `SecurityFilterChain` | 启动报 `UnreachableFilterChainException` | **不要**自己写 `SecurityFilterChain`，用 `web4j.access.permit-all` 配置 |
| Redis 反序列化得到 `LinkedHashMap` | 会话读不出来，永远 401 | 必须 `enableUnsafeDefaultTyping()`，否则没有 `@class` 类型信息 |
| `enc-key` 长度 | 启动报 `存储加密失败，已中断写操作` | 解码后必须**正好 32 字节** |
| cache4j 不接受 null 命中 | 查不存在的用户抛 `NullPointerException` | `@Cacheable(unless = "#result == null")` |
| Spring 的 `sync` 与 `unless` 互斥 | 启动报 `A sync=true operation does not support the unless attribute` | 两者只能选一个 |
| `@JsonIgnore` 挡住反序列化 | 请求体的 `password` 收不到，报 `HttpMessageNotReadableException` | 改用 `@JsonProperty(access = WRITE_ONLY)` |
| `blindIndexField` 未指定 | `name_idx` 列永远是 NULL | 实体要显式声明 `nameIdx` 字段并在注解里指向它 |
| 以为 `cache4j.*` 能配在 yml 里 | 配置静默不生效——`cache4j` 根本没有 `@ConfigurationProperties` | 缓存参数只能走 `cache_strategy` 表 |
| `web4j.internal.secret` 写成明文 | 启动报 `Illegal base64 character` | 它必须 Base64；而 `web4j.session.secret` 是明文 |
| 启动日志出现 `Using generated security password` | Spring Boot 建了个用不上的内存用户 | `spring.autoconfigure.exclude` 排除 `UserDetailsServiceAutoConfiguration`（注解形式实测不生效） |

---

## 配置

```yaml
sensitive:
  encrypt:
    mode: MODERN
    blind-index-granularity: BIGRAM
    keys:
      - mode: MODERN
        enc-key: <32 字节 Base64>

# cache4j 不读 application.yml —— 缓存参数全在 cache_strategy 表
# （见上面「缓存策略仓库」一节）

web4j:
  internal:
    secret: <Base64>              # 内部调用签名密钥
  session:
    secret: <明文，≥16 字节>       # 会话令牌签名密钥
    token-key: x-web4j-token
    csrf-key: x-web4j-csrf
  access:
    permit-all:
      - /api/auth/login
      - /api/public/**
    source: header                # 或 cookie
```

### 三种密钥的编码不同

这个容易踩坑：

| 配置项 | 编码 | 最小长度 |
|---|---|---|
| `sensitive.encrypt.keys[].enc-key` | Base64 | 解码后**正好 32 字节** |
| `web4j.internal.secret` | Base64 | 解码后 32 字节 |
| `web4j.session.secret` | **明文** | 16 字节 |

`web4j.internal.secret` 写明文会报 `Illegal base64 character`——因为它会被 Base64 解码后用作 HMAC key。
`web4j.session.secret` 反过来，直接 `getBytes()`，写 Base64 也能跑但语义不对。

**所有密钥都是硬编码的，只为让 demo 能直接跑起来。** 生产环境必须从环境变量或 KMS 注入——整个体系的安全强度都取决于这一件事。

---

## 文档

| 文档 | 内容 |
|---|---|
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | 三库整合的架构、数据流、装配细节 |
| [cache4j 文档](../../../cache4j/docs/) | 两层缓存的设计 |
| [sensitive4j 文档](../../../sensitive4j/docs/) | 脱敏与加密 |
| [web4j 文档](../../../web4j/docs/) | 认证与会话 |

---

## License

Apache License 2.0 — 见 [LICENSE](../../LICENSE)
