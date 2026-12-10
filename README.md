# demo4j

> 三个库的**可运行示例**，共四个应用。每个都是 `java -jar` 就能跑起来的完整工程，不是代码片段。

示例依赖真实中间件（Redis / MySQL），和库本身的生命周期无关——所以单独放一个仓库，不混进库的构建。

`demo4j` 本身是聚合工程，`mvn install` 一次构建全部。

---

## 四个示例

| 示例 | 演示什么 | 前置依赖 | 端口 |
|---|---|---|---|
| [`user-center-demo`](user-center-demo/) | **三者整合**：cache4j + sensitive4j + web4j-security | Redis、MySQL | 8084 |
| [`cache4j-demo`](cache4j-demo/) | 两层缓存：Caffeine 本地 + Redis 中央 + MyBatis-Flex | Redis、MySQL | 8080 |
| [`web4j-demo`](web4j-demo/) | 三个 starter 各跑一个应用：MVC / Security / Shiro | Redis | 8081/8082/8083 |
| [`sensitive4j-demo`](sensitive4j-demo/) | 脱敏 + 加密 + 存储加密 + 日志 + 三种前端 | 无（SQLite 文件） | 8080 |

前三个是**单点深入**，`user-center-demo` 是**组合验证**——重点在它们的交界处。

> ⚠️ `cache4j-demo` 和 `sensitive4j-demo` 都用 8080，**不要同时启动**。`user-center-demo` 用 8084，可以和它们共存。

---

## 快速开始

### 前置条件

| | 版本 | 说明 |
|---|---|---|
| JDK | 17+ | 四个示例一致 |
| Maven | 3.8+ | |
| Redis | 6+ | `cache4j-demo` 和 `web4j-demo` 都需要 |
| MySQL | 8+ | 只有 `cache4j-demo` 需要 |

`sensitive4j-demo` 用 SQLite 文件库，**不需要装任何中间件**。

MySQL 连接：`127.0.0.1:3306`，账号 `test` / `password`，库 `test`。表结构在 `src/main/resources/db/schema.sql`，首次启动自动建表。

### 装库到本地仓库

示例依赖各库的 SNAPSHOT，先装上（顺序不能乱，`util4j` 被 `web4j` 依赖）：

```bash
cd ../standard4j  && mvn install -DskipTests
cd ../util4j      && mvn install -DskipTests
cd ../cache4j     && mvn install -DskipTests
cd ../sensitive4j && mvn install -DskipTests
cd ../web4j       && mvn install -DskipTests
```

如果 `~/.m2` 不可写，加 `-Dmaven.repo.local=<可写目录>`，示例构建时也要带同一参数。

根目录那个 `install.sh` 就是干这件事的本地脚本（没纳入版本控制，纯图方便）。

### 一次构建全部

`demo4j` 是聚合工程，根 pom 统一了 Java 版本、Boot 版本和各库 SNAPSHOT 版本：

```bash
mvn install -DskipTests
```

编译不需要 MySQL / Redis 就绪——它们只在**运行时**被连接。

想只构建一个：

```bash
mvn -pl user-center-demo -am install -DskipTests
```

`-am` 不能省：`-pl` 单独构建时不带兄弟模块，缺的依赖要能从本地仓库解析到才行。

### 跑起来

```bash
# cache4j-demo（需要 Redis + MySQL，端口 8080）
cd cache4j-demo/cache4j-spring-starter-caffeine-redis-demo
mvn spring-boot:run

# web4j-demo（三个应用，可以都跑）
cd web4j-demo
mvn -pl web4j-mvc-demo      -am spring-boot:run     # 8081
mvn -pl web4j-security-demo -am spring-boot:run     # 8082
mvn -pl web4j-shiro-demo    -am spring-boot:run     # 8083

# sensitive4j-demo（不需要中间件）
cd sensitive4j-demo
mvn spring-boot:run

# user-center-demo（需要 Redis + MySQL，端口 8084）
cd user-center-demo
mvn spring-boot:run
```

也可以从根目录直接指定模块：

```bash
mvn -pl user-center-demo -am spring-boot:run -Dmaven.repo.local=<可写目录>
```

---

## user-center-demo

一个应用里同时用三个库：`cache4j` 两层缓存 + `sensitive4j` 脱敏加密 + `web4j` 安全认证。

**最值得看的是"三层各存什么"**：

| 位置 | 敏感字段形态 | 为什么 |
|---|---|---|
| MySQL | `_st:AQHn_mc5ktnmQyVi...` | 纯密文，存储侧不需要展示 |
| Redis（中央缓存） | `_mask\|MODERN\|...\|138****5678` | 信封含掩码，缓存是为了快速展示 |
| 本地缓存 | 明文对象 | 进程内、不经网络 |
| 接口响应 | `_mask\|MODERN\|...\|138****5678` | 前端取第六段展示 |

中央缓存用 `_mask` 而不是 `_st:` 是刻意选择——`_st:` 没有掩码段，读出来还要再解密一次才能用。

实现上靠 `RedisTemplate.getValueSerializer()` 挂一个带 `SensitiveModule` 的 Jackson：

```java
GenericJacksonJsonRedisSerializer.builder()
    .customize(b -> b.addModule(new SensitiveModule(encryptionContext)))
    .enableUnsafeDefaultTyping()
    .build();
```

详细说明见 [user-center-demo/README](user-center-demo/README.md)。

## cache4j-demo

两层缓存的完整链路。Caffeine 做本地副本、Redis 做中央、MyBatis-Flex 做数据源。

**能观察到什么**：

- 热点 key 才进本地（`DYNAMIC` 策略）
- 改一个 key，其他节点的本地副本按版本失效
- 请求合并：同一 key 的并发回源只执行一次
- 负副本：不存在的 key 也不重复查库

启动后访问 <http://localhost:8080/>，按页面提示操作。

详细说明见 [cache4j-demo/README](cache4j-demo/cache4j-spring-starter-caffeine-redis-demo/README.md)。

---

## web4j-demo

三个应用演示三种安全框架选型。**代码几乎一样，只有依赖和配置不同**——这是 `web4j` 的关键设计：换安全框架不改业务代码。

### 三者差异

| 应用 | 依赖 | 认证方式 |
|---|---|---|
| `web4j-mvc-demo` | 只引 `web4j-spring-mvc-starter` | `Web4jAuthFilter`（不接安全框架） |
| `web4j-security-demo` | 只引 `web4j-spring-security-starter` | Spring Security `FilterChain` |
| `web4j-shiro-demo` | 只引 `web4j-spring-shiro-starter` | Shiro `Realm` |

### 走一遍

```bash
# 公开接口，直接返回
curl http://localhost:8081/api/public/hello

# 需要登录但没有凭证 → 401
curl -i http://localhost:8081/api/users/me

# 登录
curl -s -X POST http://localhost:8081/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin"}' | tee /tmp/login.json

# 带凭证访问
TOKEN=$(python3 -c 'import json;print(json.load(open("/tmp/login.json"))["data"]["token"])')
curl -s -H "x-web4j-token: $TOKEN" http://localhost:8081/api/users/me

# 写方法要 CSRF，缺了是 403
CSRF=$(python3 -c 'import json;print(json.load(open("/tmp/login.json"))["data"]["csrf"])')
curl -s -X POST http://localhost:8081/api/users \
  -H "x-web4j-token: $TOKEN" -H "x-web4j-csrf: $CSRF" \
  -H 'Content-Type: application/json' -d '{"name":"张三"}'
```

**注意**：`GET` 不带 CSRF，`POST` / `PUT` / `DELETE` 必须带。

---

## sensitive4j-demo

一条敏感数据从数据库到浏览器再回来的完整链路。

**不需要装中间件**——用 SQLite 文件库，库就在项目目录下：

```bash
sqlite3 sensitive4j-demo/sensitive4j-demo.db "SELECT * FROM demo_user;"
```

能看到 `name` / `mobile` / `id_card` 都是 `_st:` 开头的密文，而 `name_idx` 是盲索引 token。

### 三个前端页面

同一个后端、同一份数据，三种前端环境：

| 页面 | 环境 | 只读展示 | 可编辑输入 |
|---|---|---|---|
| `/vanilla.html` | 原生 JS | `bindTemplates` + `{{ x \| mask }}` | `input.value = mask(x)` + `oninput` |
| `/vue.html` | Vue 3 | `{{ $mask(x) }}` | `:value="$mask(x)"` + `@input` |
| `/react.html` | React 18 | `<SensitiveText value={x} />` | `value={mask(x)}` + `onChange` |

**前端只有两条逻辑**：渲染（信封 → 掩码）、绑定（输入写回 `user.field`）。

写回后 `user.field` 从信封变成明文，再渲染就是用户输入的值。**没有额外状态，没有"改没改"的判断**——提交时整个 `user` 发回去，后端信封和明文都能收。

每个页面还内置了**实现代码的展示块**——点开就能看到这一页是怎么写的。

三个页面做的事完全一样：拉数据 → 显示掩码 → 保存时未改字段回传原始信封。这是"后端能还原"的直接证据。

### 最能说明问题的一个接口

```bash
curl -G --data-urlencode 'keyword=三丰' \
  http://localhost:8080/api/users/fuzzy-search
```

```json
{
  "keyword": "三丰",
  "tokens": [" O9w0EN9b "],
  "byPlainIds": [],        ← 用明文查：0 条
  "byIndexIds": [1]        ← 用盲索引 token 查：有结果
}
```

同一个关键词，明文查不到、token 查得到——因为 `name` 列存密文，`name_idx` 列存 token。

详细说明见 [sensitive4j-demo/README](sensitive4j-demo/README.md)。

---

## 文档

| 文档 | 内容 |
|---|---|
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | 四个示例的组织方式、为什么做聚合、依赖管理 |

各示例的详细说明在各自的 README 里。

---

## License

Apache License 2.0 — 见 [LICENSE](LICENSE)
