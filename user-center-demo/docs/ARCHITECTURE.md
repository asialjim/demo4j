# user-center-demo 架构

## 定位

一个应用里同时用 `cache4j`、`sensitive4j`、`web4j`。

**不是三个 demo 拼在一起**——三者共用同一条请求链路，每一层的输出是下一层的输入。要看的是**它们的交界处**：

```text
web4j 认证  →  cache4j 缓存  →  sensitive4j 加解密/脱敏  →  HTTP
                    ↑                    ↓
                    └────── MyBatis ─────┘
```

## 技术选型

| 决策 | 选择 | 理由 |
|---|---|---|
| Web | Spring Boot 4.2.0 + Spring MVC | 三个库都对齐这个版本 |
| 认证 | `web4j-spring-security-starter` | SessionToken 无状态令牌 + CSRF 双令牌 |
| 会话存储 | Redis（自己实现 `SessionStore`） | 多实例共享；web4j 只给契约 |
| 缓存 | `cache4j-spring-starter-caffeine-redis` | 本地 Caffeine + 中央 Redis |
| 持久化 | MyBatis 3.5.19 + MySQL 8 | Boot 4 无 mybatis-starter，手工装配 |
| 脱敏 | `sensitive4j-jackson` | 接口 JSON 与日志 |
| 存储加密 | `sensitive4j-mybatis` | `_st:` 密文 + 盲索引 |
| 中央缓存序列化 | Jackson + `SensitiveModule` | 让 Redis 里存 `_mask` 信封 |

## 分层

```text
┌──────────────────────────────────────────────────────────┐
│  web/          AuthController · UserController           │
├──────────────────────────────────────────────────────────┤
│  service/      UserService（@Cacheable / @CacheEvict）    │
├──────────────────────────────────────────────────────────┤
│  cache/        UserCache（CacheBlock 枚举）               │
│  session/      RedisSessionStore（SessionStore 实现）     │
├──────────────────────────────────────────────────────────┤
│  mapper/       UserMapper（SQL 不感知加密）                │
├──────────────────────────────────────────────────────────┤
│  po/           UserEntity（@Sensitive + @StoreEncrypt）   │
├──────────────────────────────────────────────────────────┤
│  config/       RedisConfig · MyBatisConfig · SessionConfig│
└──────────────────────────────────────────────────────────┘
```

## 核心：三个"存什么"的决策

### 决策一：数据库存 `_st:` 纯密文

```java
@Sensitive(SensitiveType.ChineseName)
@StoreEncrypt(searchable = true, blindIndexField = "nameIdx")
private String name;
```

`@StoreEncrypt` 由 `StoreEncryptInterceptor` 在 MyBatis 的 `Executor` 层执行——**原地修改参数和结果**，Mapper 接口和 SQL 完全不用改。

```sql
-- 数据库里
name      = _st:AQG7JMNVRo9T8PGsQMl29I72UTIawXYcbMDg
name_idx  = HSS34vZz 2-zEcf2d
```

`name_idx` 是盲索引列——分词加密后的 token。`name` 列是密文没法 `LIKE`，但 `name_idx` 可以。

### 决策二：中央缓存存 `_mask` 信封

这是整个 demo 最关键的一处。

**问题**：`@Cacheable` 在 Service 层，拿到的已经是解密后的明文对象。缓存中央（Redis）时必须序列化，那存明文还是密文？

**选择**：`_mask` 信封。因为：

| | `_st:` | `_mask` |
|---|---|---|
| 有掩码段 | ✗ | ✓ |
| 反序列化后可用 | 需要额外解密 | 自动解密 |
| 被 dump 时泄露 | 只有密文 | 只有 `138****5678` |

缓存是为了"让下次读变快"，读出来不该再走一趟解密。而且 `_mask` 信封即使被 dump，攻击者看到的也是掩码。

**实现**：`cache4j-spring-starter-caffeine-redis` **不管 `RedisTemplate`**——它只装配本地缓存的
Provider；中央层由 `cache4j-spring-redis` 消费应用提供的 `RedisTemplate<String, Object>`。
所以这个 Bean 是集成方必须写的（`demo4j/cache4j-demo` 里也是同样写法），不是重复造轮子。

自定义 `RedisTemplate` 时值编码完全可控：

```java
@Bean
@ConditionalOnMissingBean(name = "redisTemplate")
public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory cf,
                                                    EncryptionContext ctx) {
    GenericJacksonJsonRedisSerializer serializer =
            GenericJacksonJsonRedisSerializer.builder()
                    .customize(b -> b
                            .addModule(new SensitiveModule(ctx))         // ← 关键
                            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES))
                    .enableUnsafeDefaultTyping()                          // ← 必须
                    .build();
    // ...
}
```

`SensitiveModule` 让序列化走 `SensitiveSerializer`、反序列化走 `SensitiveDeserializer`：

```text
写：明文 → _mask|MODERN|nonce|cipher|mac|138****5678
读：_mask 信封 → 解密 → 明文
```

### 决策三：本地缓存存明文对象

本地缓存（Caffeine）持有的是**对象引用**，不经过序列化。

```text
@Cacheable
  → 本地命中：直接返回同一个 UserEntity 实例（明文）
  → 中央命中：Redis 取 _mask 信封 → 反序列化解密 → 明文 UserEntity → 回填本地
```

所以本地缓存里永远是明文。这是安全的——对象在 JVM 堆里，不经过网络，也不落盘。

## 组件装配

### `Web4jAuthenticationFilter` 从哪来

`web4j-spring-security-starter` **自带完整的 `SecurityFilterChain`**：

```java
// Web4jSecurityStarterAutoConfiguration 里
@Bean
@ConditionalOnMissingBean(name = "web4jSecurityFilterChain")
public SecurityFilterChain web4jSecurityFilterChain(...) {
    http.sessionManagement(STATELESS)
        .csrf(disable)                                    // 用 web4j 自己的双令牌
        .authorizeHttpRequests(auth -> {
            auth.requestMatchers(permitAll).permitAll();
            auth.anyRequest().authenticated();
        })
        .addFilterBefore(web4jFilter, AnonymousAuthenticationFilter.class);
    return http.build();
}
```

**所以不要自己写 `SecurityFilterChain`**——会报 `UnreachableFilterChainException`（两个都匹配 `anyRequest`）。

免认证路径靠配置：

```yaml
web4j:
  access:
    permit-all:
      - /api/auth/login
      - /api/public/**
```

### `Web4jAuthenticator` 要自己装配

它不是自动配置出来的，因为：

- 密钥从哪来是部署决策
- `SessionStore` 用哪个实现是部署决策

```java
@Bean
public Web4jAuthenticator web4jAuthenticator(SessionStore<Web4jSession> store,
                                             @Value("${demo.session.secret}") String secret) {
    return new Web4jAuthenticator(store, secret.getBytes(UTF_8));
}
```

### `SessionStore` 的 Redis 实现

```java
public interface SessionStore<S extends Web4jSession> {
    Duration ttl();
    S put(S session);
    S get(String sessionId);
    void remove(String sessionId);
    Set<String> putUserSessions(String userid, Set<String> sessionIds);
    Set<String> getUserSessions(String userid);
    void removeUserSessions(String userid);
}
```

键设计：

```text
uc:sess:{sessionId}     →  Web4jSession（TTL = 30 分钟）
uc:user-sess:{userid}   →  Set<sessionId>（支持踢掉某用户全部会话）
```

第二个键支持"改密码后强制重登"、"封号"。

### MyBatis 手工装配

Spring Boot 4 没有适配的 `mybatis-spring-boot-starter`，所以：

```java
@Bean
public SqlSessionFactory sqlSessionFactory(DataSource ds, StoreEncryptInterceptor enc) {
    SqlSessionFactoryBean factory = new SqlSessionFactoryBean();
    factory.setDataSource(ds);

    Configuration conf = new Configuration();
    conf.setMapUnderscoreToCamelCase(true);        // id_card → idCard
    factory.setConfiguration(conf);

    factory.setPlugins(new Interceptor[]{enc});    // ← 漏了这行加密不生效，且不报错
    return factory.getObject();
}
```

**`setPlugins` 是最容易漏的一步**——漏了之后数据以明文入库，没有任何报错。

## 启动初始化：幂等创建 root

`support/RootUserInitializer` 实现 `ApplicationRunner`：

```java
public void run(ApplicationArguments args) {
    if (userService.findByUsername("root") != null) {
        log.debug("[init]-root-已存在跳过");
        return;
    }
    // 通过 UserService.create 创建 —— 走完整加密链路
}
```

### 为什么不是 SQL 脚本

| | SQL `INSERT` | `ApplicationRunner` |
|---|---|---|
| 加密 | 绕过拦截器，明文入库 | 走 `StoreEncryptInterceptor`，`_st:` 密文 |
| 盲索引 | `name_idx` 为 NULL | 自动写 token |
| 幂等 | MySQL 无 `INSERT IF NOT EXISTS` | 一句 `findByUsername()` |
| 缓存 | 不知道有新数据 | `@CacheEvict` 让列表失效 |

### 为什么 `schema.sql` 不再 TRUNCATE

`TRUNCATE` + `INSERT` 的组合会让"已存在则跳过"这条分支**永远不命中**——每次启动表都是空的，root 每次都重建。

所以职责拆开：

```text
schema.sql             只建表（幂等，DDL 用 IF NOT EXISTS）
RootUserInitializer    幂等插数据（DML，运行期判断）
```

这也符合"数据和结构分离"的常规实践。

### 敏感字段是密文的证明

```sql
mysql> SELECT username, LEFT(mobile,16) FROM uc_user;
root    _st:AQGDhD5VG8o8
```

如果是 SQL 直接插的，这里会是 `13800000000`。

---

## 缓存策略：枚举声明 + 数据库覆盖

### 声明层：`CacheBlock` 枚举

```java
public enum UserCache implements CacheBlock {
    USER_DETAIL("uc:user:detail", "用户详情", LocalStrategy.DYNAMIC),
    USER_LIST("uc:user:list", "用户列表", LocalStrategy.NONE);
}
```

| 块 | 本地策略 | 理由 |
|---|---|---|
| `USER_DETAIL` | `DYNAMIC` | 用户访问是长尾分布，只有热点该占本地 |
| `USER_LIST` | `NONE` | 集合太大且变化频繁，不吃本地副本 |

用枚举而不是字符串，因为 `@Cacheable(cacheNames = ...)` 的参数拼错编译器检查不到。但注解要求编译期常量，所以枚举里另留一份 `public static final String`。

### 覆盖层：`cache_strategy` 表

枚举只给"合理的默认值"。真正的参数（TTL、对账间隔、热度阈值等 36 项）存在数据库：

```text
CacheBlock 枚举  →  CacheBlockTranslator  →  默认 CacheStrategyProperty
                                                    ↑ 被非 null 值覆盖
cache_strategy 表  →  DatabaseCacheStrategyDataSource
```

`Cache4jConfig` 把 `CacheStrategyDataSource` 换成数据库实现：

```java
@Bean
@ConditionalOnMissingBean(CacheStrategyDataSource.class)
public CacheStrategyDataSource cacheStrategyDataSource(CacheStrategyMapper mapper) {
    return new DatabaseCacheStrategyDataSource(mapper);
}
```

### 为什么必须提供这个 Bean

不提供时 `cache4j` 用 `CacheStrategyDataSource.Default`，日志里出现：

```text
WARN [Cache4jSpring装配]-缓存策略注册-未提供缓存策略仓库数据源
```

这时策略**只能**来自枚举，调参必须改代码发版。

### 取值优先级

```text
表里没这个 namespace    →  完全用默认
enabled = 0            →  完全用默认
某列是 NULL            →  该字段用默认
某列有值               →  用表里的值
```

这个"非 null 覆盖"的语义让**加新列不需要回填历史数据**——旧数据里新列的 NULL 自然回落到默认值。

### 与官方 demo 的实现差异

| | `cache4j-demo` | 本工程 |
|---|---|---|
| ORM | MyBatis-Flex（`QueryChain` / `Page`） | 原生 MyBatis（`@Select` / `<script>`） |
| 行映射 | 42 字段 POJO + MapStruct `CacheStrategyConverter` | `Map<String,Object>` + `mergeWithDefault` 集中转换 |
| 列 → 字段 | MapStruct 自动 | 手写 `if (nonNull(row, "col")) d.setField(...)` |

用 `Map` 省掉了一个 42 字段的实体类和一套 MapStruct 配置，代价是失去编译期检查——所以映射逻辑全部集中在 `DatabaseCacheStrategyDataSource.mergeWithDefault` 一个方法里，改列名时只改这一处。

### 策略生效时机

**启动时读取并缓存**。改库后需要重启应用才生效：

```text
实测：库里 central_ttl = 777  →  Redis TTL = 809 秒（777 × 1.04，抖动 4%）
      库里 central_ttl = 100  →  重启后 TTL = 108 秒
```

要让改动热生效，`cache4j` 侧需要提供策略刷新机制——当前版本没有，这是已知限制。

## 密钥与配置

```yaml
sensitive:
  encrypt:
    keys:
      - mode: MODERN
        enc-key: <32 字节 Base64>

demo:
  session:
    secret: <至少 16 字节明文>
```

两个密钥的**编码方式不同**：

| 配置项 | 编码 | 代码里怎么用 |
|---|---|---|
| `sensitive.encrypt.keys[].enc-key` | Base64 | `sensitive4j` 内部解码 |
| `demo.session.secret` | **明文** | `SessionConfig` 直接 `getBytes()` |

`enc-key` 解码后必须**正好 32 字节**，否则启动报 `存储加密失败，已中断写操作`。

## 与其它 demo 的关系

```text
demo4j/
├── cache4j-demo/        只演示缓存
├── web4j-demo/          只演示安全框架选型
├── sensitive4j-demo/    只演示脱敏加密 + 三种前端
└── user-center-demo/    三者整合（本工程）
```

前三个是"单点深入"，本工程是"组合验证"——重点不在于各自怎么用，而在于**它们交界处发生了什么**。

## 相关文档

- [cache4j ARCHITECTURE](../../../cache4j/docs/ARCHITECTURE.md)
- [sensitive4j STORAGE](../../../sensitive4j/docs/STORAGE.md)
- [web4j SECURITY](../../../web4j/docs/SECURITY.md)
- [web4j SESSION](../../../web4j/docs/SESSION.md)
