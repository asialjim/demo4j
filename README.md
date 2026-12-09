# demo4j

各个 `*4j` 库的**可运行示例**。

本仓库只是目录，不是聚合工程——每个 `*-demo` 目录下有自己独立的 `pom.xml`，
各自管各自的依赖与构建。

```text
demo4j/
├── cache4j-demo/         cache4j：Caffeine 本地 + Redis 中央 + MyBatis-Flex
├── web4j-demo/           web4j：三个 starter 各一个应用
└── sensitive4j-demo/     sensitive4j：脱敏 + 加密 + 存储 + 日志 + 三种前端
```

## cache4j-demo

见 [cache4j-spring-starter-caffeine-redis-demo](cache4j-demo/cache4j-spring-starter-caffeine-redis-demo/README.md)。

需要 **Redis**（`127.0.0.1:6379`）和 **MySQL**（`localhost:3306/test`，账号 `test/password`）。

## sensitive4j-demo

见 [sensitive4j-demo/README.md](sensitive4j-demo/README.md)。

一条数据从数据库到浏览器再回来，走完 sensitive4j 的每一层：

```text
数据库 _st:xxx  →  实体明文  →  接口 _mask 信封  →  浏览器掩码
                                      ↓
                                 回传信封 → 解密 → 加密写库
```

**不需要额外装数据库**——用 H2 内存库。启动后打开 <http://localhost:8080/> 有三个前端页面：

| 页面 | 环境 | 表单方案 |
|---|---|---|
| `/vanilla.html` | 原生 JS | `maskedField` |
| `/vue.html` | Vue 3 | `Plugin` + `computed` |
| `/react.html` | React 18 | `Hook` + `useMemo` |

三个页面做的事完全一样，只是各自的响应式手段不同。

## web4j-demo

三个应用共用一套业务接口（`web4j-demo-common`），只在**认证方式**上不同。
三者的外部行为完全一致——同样的请求，同样的响应。

| 模块 | 端口 | 认证由谁做 |
|---|---|---|
| `web4j-mvc-demo` | 8081 | web4j 自己的 `Web4jAuthFilter` |
| `web4j-security-demo` | 8082 | Spring Security 的过滤链 |
| `web4j-shiro-demo` | 8083 | Shiro 的过滤链 |

### 前置条件

**Redis**，`127.0.0.1:6379`，无密码。三个应用共用同一台实例存会话。

```bash
redis-cli -h 127.0.0.1 -p 6379 ping     # 期望 PONG
```

会话存储用 Redis 是为了演示"多副本共享会话"这个真实需求。web4j 本身不提供
`SessionStore` 实现——`SessionStore` 存哪是部署决定。

### 构建与启动

```bash
cd demo4j/web4j-demo

# 先把 web4j 装进本地仓库
cd ../../web4j && mvn -Dmaven.repo.local=<可写仓库> install -DskipTests
cd ../demo4j/web4j-demo

mvn -Dmaven.repo.local=<可写仓库> clean package -DskipTests

# 三个都启动
java -jar web4j-mvc-demo/target/web4j-mvc-demo-1.0.0-SNAPSHOT.jar
java -jar web4j-security-demo/target/web4j-security-demo-1.0.0-SNAPSHOT.jar
java -jar web4j-shiro-demo/target/web4j-shiro-demo-1.0.0-SNAPSHOT.jar
```

本机 `~/.m2` 只读，必须指定可写的本地仓库。

### 接口清单

三个应用的路径完全一致，把端口换掉即可。

```text
GET  /demo/public/hello        公开，无需登录
POST /demo/auth/login          登录，返回 token 与 csrf
POST /demo/auth/logout         登出
GET  /demo/auth/new-session-id 生成随机会话编号
GET  /demo/me                  需要登录，返回当前会话
GET  /demo/page/items          分页查询
GET  /demo/page/raw            验证 @IgnoreWrapResult（返回裸字符串）
GET  /demo/boom/business       业务异常（422）
GET  /demo/boom/system         系统异常（503）
GET  /demo/boom/unmapped       未映射异常（500）
GET  /demo/boom/error          Error（503）
```

### 走一遍

```bash
B=http://localhost:8081

# 公开接口，直接返回
curl $B/demo/public/hello

# 需要登录但没有凭证 → 401
curl $B/demo/me

# 登录
LOGIN=$(curl -s -X POST $B/demo/auth/login \
    -H 'Content-Type: application/json' \
    -d '{"username":"alice","roles":["ADMIN"]}')
echo $LOGIN

TOKEN=$(echo $LOGIN | python3 -c "import sys,json;print(json.load(sys.stdin)['data']['token'])")
CSRF=$(echo $LOGIN  | python3 -c "import sys,json;print(json.load(sys.stdin)['data']['csrf'])")

# 带凭证访问
curl -H "x-web4j-token: $TOKEN" $B/demo/me

# 分页
curl -H "x-web4j-token: $TOKEN" "$B/demo/page/items?page=2&size=5"

# 写方法要 CSRF，缺了是 403
curl -X POST -H "x-web4j-token: $TOKEN" \
    -H 'Content-Type: application/json' \
    -d "{\"token\":\"$TOKEN\",\"csrf\":\"$CSRF\"}" \
    $B/demo/auth/logout
```

### 三者的差异

**只有配置文件不同。**

```yaml
# web4j-mvc-demo: 只引 web4j-spring-mvc-starter
# web4j-security-demo: 只引 web4j-spring-security-starter
# web4j-shiro-demo: 只引 web4j-spring-shiro-starter
```

`web4j.access.permit-all` 这一份配置在三个应用里含义完全相同——starter 负责把它翻译成
各自框架的语义：

| | 访问规则 |
|---|---|
| 基础认证 | `Web4jAuthFilter` 匹配路径 |
| Spring Security | `authorizeHttpRequests(...).permitAll()` |
| Shiro | `filterChainDefinitionMap` 里的 `anon` |

业务代码用 `Web4jSessionContext.require(request)` 取会话，三条路径都能拿到——
这正是"换安全框架不用改业务代码"的意义。

### 配置里必须注意的

**`web4j.session.secret` 在这个 demo 里是硬编码的**，只为能直接跑起来。
生产环境必须从环境变量或密钥管理注入。

**Shiro 的 `filter-chain` 如果要写**，key 里有 `/` 和 `*`，property 语法要加方括号：

```yaml
web4j:
  shiro:
    filter-chain:
      "[/admin/**]": roles[ADMIN]     # ✓
      # /admin/**: roles[ADMIN]       # ✗ . 会被当层级分隔符
```
