# Redis 限流 vs Sentinel 限流：应用场景对比

## 一、核心区别

先说结论：

| | Redis 限流 | Sentinel 限流 |
|--|-----------|--------------|
| 本质 | 分布式计数器 | 本地流量控制 + 熔断 |
| 数据存储 | Redis（集中式） | 应用内存（分散式） |
| 精确度 | 精确（全局共享） | 近似（单机统计） |
| 性能开销 | 有网络 RTT | 极低（本地计算） |
| 适合粒度 | 用户级、资源级 | 接口级、服务级 |
| 熔断降级 | ✗ | ✓ |
| 实时监控 | 需自建 | Dashboard 开箱即用 |

---

## 二、应用场景区别

### 2.1 Redis 限流适合的场景

**核心特征：需要跨实例共享同一个计数器**

```
场景1：用户级限频
  同一个用户，无论请求打到哪台机器，都共享同一个计数
  例：用户每天最多发 5 条短信验证码

场景2：资源级全局限制
  某个商品的库存只有 100 件，所有实例共享这 100 的配额
  例：限购活动，每个用户最多购买 2 件

场景3：外部 API 调用限频
  调用第三方 API（短信、邮件、支付）有全局配额限制
  例：短信服务商每分钟最多发 1000 条，所有实例共享这个配额
```

### 2.2 Sentinel 限流适合的场景

**核心特征：保护服务本身不被打垮，不关心"谁"在调用**

```
场景1：接口 QPS 保护
  /api/order/create 每秒最多处理 500 个请求
  超出直接拒绝，保护数据库不被打垮

场景2：依赖服务熔断
  调用库存服务超时率 > 50%，自动熔断，快速失败
  防止慢调用拖垮整个订单服务

场景3：系统自适应保护
  CPU > 80% 时自动收紧入口流量
  防止服务器过载崩溃
```

### 2.3 两者的本质差异

```
Redis 限流回答的问题：
  "这个用户/这个资源，在全局范围内还有多少配额？"

Sentinel 限流回答的问题：
  "当前这台机器，还能处理多少请求？"
```

---

## 三、完全用 Sentinel 做分布式限流

Sentinel 1.4+ 提供了集群限流能力，通过 **Token Server** 实现全局共享配额。

### 3.1 架构

```
                    ┌─────────────────┐
                    │   Token Server  │
                    │  （全局配额管理）  │
                    │  总 QPS = 1000  │
                    └────────┬────────┘
                             │ 发放令牌
              ┌──────────────┼──────────────┐
              ▼              ▼              ▼
        ┌──────────┐  ┌──────────┐  ┌──────────┐
        │ 实例 A   │  │ 实例 B   │  │ 实例 C   │
        │Token     │  │Token     │  │Token     │
        │Client    │  │Client    │  │Client    │
        └──────────┘  └──────────┘  └──────────┘
          请求令牌       请求令牌       请求令牌
          ~333 QPS      ~333 QPS      ~333 QPS
```

**Token Server 不可用时**：自动降级为单机限流，不影响可用性。

### 3.2 集群限流配置

**pom.xml 添加依赖：**
```xml
<dependency>
    <groupId>com.alibaba.csp</groupId>
    <artifactId>sentinel-cluster-client-default</artifactId>
    <version>1.8.8</version>
</dependency>
<dependency>
    <groupId>com.alibaba.csp</groupId>
    <artifactId>sentinel-cluster-server-default</artifactId>
    <version>1.8.8</version>
</dependency>
```

**Token Client 配置（每个应用实例）：**
```java
// 指定 Token Server 地址
ClusterClientAssignConfig assignConfig = new ClusterClientAssignConfig();
assignConfig.setServerHost("token-server-host");
assignConfig.setServerPort(11111);
ClusterClientConfigManager.applyNewAssignConfig(assignConfig);

// 设置请求超时（超时后降级到本地限流）
ClusterClientConfig clientConfig = new ClusterClientConfig();
clientConfig.setRequestTimeout(20); // 20ms
ClusterClientConfigManager.applyNewConfig(clientConfig);

// 切换为 Token Client 模式
ClusterStateManager.applyState(ClusterStateManager.CLUSTER_CLIENT);
```

**集群限流规则（关键：clusterMode=true）：**
```java
FlowRule rule = new FlowRule("createOrder");
rule.setGrade(RuleConstant.FLOW_GRADE_QPS);
rule.setCount(1000);          // 集群总 QPS 阈值
rule.setClusterMode(true);    // 开启集群模式

ClusterFlowConfig clusterConfig = new ClusterFlowConfig();
clusterConfig.setFlowId(10001L);  // 全局唯一规则 ID
clusterConfig.setThresholdType(ClusterRuleConstant.FLOW_THRESHOLD_GLOBAL);
clusterConfig.setFallbackToLocalWhenFail(true);  // Token Server 不可用时降级
rule.setClusterConfig(clusterConfig);

FlowRuleManager.loadRules(Collections.singletonList(rule));
```

**Nacos 持久化配置（生产推荐）：**
```json
[
  {
    "resource": "createOrder",
    "grade": 1,
    "count": 1000,
    "clusterMode": true,
    "clusterConfig": {
      "flowId": 10001,
      "thresholdType": 1,
      "fallbackToLocalWhenFail": true
    }
  }
]
```

---

## 四、实战场景：商品限购

### 4.1 场景描述

```
需求：
  - 某商品限购活动，每个用户最多购买 2 件
  - 活动期间全站并发极高，需要保护下单接口
  - 库存只有 1000 件，防止超卖

两个问题：
  1. 用户级限购（每人最多 2 件）→ 需要全局共享，用 Redis
  2. 接口级保护（下单接口 QPS 限制）→ 保护服务，用 Sentinel
```

### 4.2 分层限流设计

```
用户请求 /api/order/create
         │
         ▼
┌─────────────────────────────┐
│  层1：Sentinel 接口级保护    │
│  规则：QPS=500（单机）       │
│  作用：防止接口被打垮         │
└──────────────┬──────────────┘
               │ 通过
               ▼
┌─────────────────────────────┐
│  层2：Redis 用户级限购       │
│  key: limit:buy:{userId}:{activityId}  │
│  规则：每用户最多购买 2 件    │
│  作用：精确控制每人配额       │
└──────────────┬──────────────┘
               │ 通过
               ▼
┌─────────────────────────────┐
│  层3：Redis 库存扣减         │
│  key: stock:{activityId}    │
│  规则：库存 > 0 才能下单     │
│  作用：防止超卖              │
└──────────────┬──────────────┘
               │ 通过
               ▼
           创建订单
```

### 4.3 完整代码

```java
@Service
public class OrderService {

    @Autowired
    private StringRedisTemplate redisTemplate;

    // Lua 脚本：原子检查并扣减用户购买次数
    private static final String CHECK_USER_LIMIT_LUA = """
            local key = KEYS[1]
            local max = tonumber(ARGV[1])
            local current = tonumber(redis.call('GET', key) or '0')
            if current >= max then
                return 0
            end
            redis.call('INCR', key)
            redis.call('EXPIRE', key, 86400)  -- 24小时过期
            return 1
            """;

    // Lua 脚本：原子检查并扣减库存
    private static final String DEDUCT_STOCK_LUA = """
            local key = KEYS[1]
            local stock = tonumber(redis.call('GET', key) or '0')
            if stock <= 0 then
                return 0
            end
            redis.call('DECR', key)
            return 1
            """;

    @SentinelResource(value = "createOrder", blockHandler = "handleBlock")
    public OrderResult createOrder(Long userId, Long activityId, int quantity) {

        // 层2：Redis 用户级限购检查
        String userLimitKey = "limit:buy:" + userId + ":" + activityId;
        Object userCheck = redisTemplate.execute(
                new DefaultRedisScript<>(CHECK_USER_LIMIT_LUA, Long.class),
                Collections.singletonList(userLimitKey),
                String.valueOf(2)  // 每人最多 2 件
        );

        if (Long.parseLong(userCheck.toString()) == 0L) {
            return OrderResult.fail("每人限购 2 件，您已达到购买上限");
        }

        // 层3：Redis 库存扣减
        String stockKey = "stock:" + activityId;
        Object stockCheck = redisTemplate.execute(
                new DefaultRedisScript<>(DEDUCT_STOCK_LUA, Long.class),
                Collections.singletonList(stockKey)
        );

        if (Long.parseLong(stockCheck.toString()) == 0L) {
            // 库存不足，回滚用户购买次数
            redisTemplate.opsForValue().decrement(userLimitKey);
            return OrderResult.fail("库存不足，活动已结束");
        }

        // 创建订单
        return doCreateOrder(userId, activityId, quantity);
    }

    // Sentinel 限流时的降级处理
    public OrderResult handleBlock(Long userId, Long activityId,
                                   int quantity, BlockException e) {
        return OrderResult.fail("系统繁忙，请稍后重试");
    }

    private OrderResult doCreateOrder(Long userId, Long activityId, int quantity) {
        // 实际下单逻辑...
        return OrderResult.success("订单创建成功");
    }
}
```

---

## 五、实战场景：短信/邮件消息限频

### 5.1 场景描述

```
需求：
  - 同一手机号，1 分钟内最多发 1 条验证码
  - 同一手机号，24 小时内最多发 5 条验证码
  - 短信服务商全局配额：每分钟最多 1000 条（所有用户合计）
  - 短信发送接口本身需要保护（防止被刷）
```

### 5.2 分层限流设计

```
请求 /api/sms/send
         │
         ▼
┌─────────────────────────────┐
│  层1：Sentinel 接口级保护    │
│  规则：QPS=200（单机）       │
│  作用：防止接口被暴力刷       │
└──────────────┬──────────────┘
               │ 通过
               ▼
┌─────────────────────────────┐
│  层2：Redis 用户级限频       │
│  key1: sms:1min:{phone}     │  1分钟内最多 1 条
│  key2: sms:24h:{phone}      │  24小时内最多 5 条
│  作用：精确控制每个号码的频率  │
└──────────────┬──────────────┘
               │ 通过
               ▼
┌─────────────────────────────┐
│  层3：Redis 全局配额         │
│  key: sms:global:quota      │  每分钟全局最多 1000 条
│  作用：控制短信服务商配额     │
└──────────────┬──────────────┘
               │ 通过
               ▼
           调用短信服务商
```

### 5.3 完整代码

```java
@Service
public class SmsService {

    @Autowired
    private StringRedisTemplate redisTemplate;

    // 多维度限频 Lua 脚本（原子检查所有维度）
    private static final String SMS_RATE_LIMIT_LUA = """
            local phone_1min_key  = KEYS[1]
            local phone_24h_key   = KEYS[2]
            local global_key      = KEYS[3]

            local max_1min        = tonumber(ARGV[1])
            local max_24h         = tonumber(ARGV[2])
            local max_global      = tonumber(ARGV[3])

            -- 检查 1 分钟限制
            local count_1min = tonumber(redis.call('GET', phone_1min_key) or '0')
            if count_1min >= max_1min then
                return 1  -- 1=1分钟超限
            end

            -- 检查 24 小时限制
            local count_24h = tonumber(redis.call('GET', phone_24h_key) or '0')
            if count_24h >= max_24h then
                return 2  -- 2=24小时超限
            end

            -- 检查全局配额
            local count_global = tonumber(redis.call('GET', global_key) or '0')
            if count_global >= max_global then
                return 3  -- 3=全局配额超限
            end

            -- 全部通过，更新计数
            redis.call('INCR', phone_1min_key)
            redis.call('EXPIRE', phone_1min_key, 60)

            redis.call('INCR', phone_24h_key)
            redis.call('EXPIRE', phone_24h_key, 86400)

            redis.call('INCR', global_key)
            redis.call('EXPIRE', global_key, 60)

            return 0  -- 0=通过
            """;

    @SentinelResource(value = "sendSms", blockHandler = "handleBlock")
    public SmsResult sendVerifyCode(String phone) {

        String phone1minKey  = "sms:1min:" + phone;
        String phone24hKey   = "sms:24h:" + phone;
        String globalKey     = "sms:global:quota";

        Object result = redisTemplate.execute(
                new DefaultRedisScript<>(SMS_RATE_LIMIT_LUA, Long.class),
                Arrays.asList(phone1minKey, phone24hKey, globalKey),
                "1",    // 1分钟最多 1 条
                "5",    // 24小时最多 5 条
                "1000"  // 全局每分钟最多 1000 条
        );

        int code = Integer.parseInt(result.toString());
        return switch (code) {
            case 0 -> doSend(phone);
            case 1 -> SmsResult.fail("发送过于频繁，请 1 分钟后再试");
            case 2 -> SmsResult.fail("今日发送次数已达上限（5条）");
            case 3 -> SmsResult.fail("系统繁忙，请稍后重试");
            default -> SmsResult.fail("未知错误");
        };
    }

    public SmsResult handleBlock(String phone, BlockException e) {
        return SmsResult.fail("系统繁忙，请稍后重试");
    }

    private SmsResult doSend(String phone) {
        // 调用短信服务商 API...
        return SmsResult.success("验证码已发送");
    }
}
```

---

## 六、Sentinel 集群限流 vs Redis 限流选型

### 6.1 Sentinel 集群限流的局限

```
Sentinel 集群限流的最小粒度是"资源"（接口/方法），
无法做到"用户级"的精确限制。

例如：
  规则：createOrder QPS=1000（集群总量）
  含义：所有用户合计每秒最多 1000 个下单请求
  无法做到：用户 A 每秒最多 1 个，用户 B 每秒最多 1 个
```

### 6.2 选型决策树

```
需要限制的是什么？
│
├── 某个接口/服务的整体吞吐量
│   └── 用 Sentinel（QPS 限流 / 集群限流）
│
├── 某个用户的行为频率
│   └── 用 Redis（key = 用户ID + 行为类型）
│
├── 某个资源的全局配额（库存、优惠券）
│   └── 用 Redis（原子扣减）
│
├── 调用第三方 API 的全局频率
│   └── 用 Redis（key = API名称 + 时间窗口）
│
└── 以上都有
    └── 分层：Sentinel 做接口保护 + Redis 做业务限制
```

### 6.3 组合使用的最佳实践

```
┌──────────────────────────────────────────────────────┐
│                    请求入口                           │
└──────────────────────┬───────────────────────────────┘
                       │
                       ▼
┌──────────────────────────────────────────────────────┐
│  Sentinel（第一道防线）                               │
│  - 接口 QPS 保护：防止服务被打垮                      │
│  - 熔断降级：防止慢调用雪崩                           │
│  - 系统保护：CPU/Load 过高时自动收紧                  │
└──────────────────────┬───────────────────────────────┘
                       │ 通过
                       ▼
┌──────────────────────────────────────────────────────┐
│  Redis（第二道防线）                                  │
│  - 用户级限频：每个用户的行为配额                     │
│  - 全局资源配额：库存、优惠券、短信条数               │
│  - 防刷：同一 IP/设备的访问频率                       │
└──────────────────────┬───────────────────────────────┘
                       │ 通过
                       ▼
                    业务逻辑
```

---

## 七、一句话总结

| | 一句话 |
|--|--------|
| Redis 限流 | 回答"这个用户/资源还有多少配额"，精确，分布式共享 |
| Sentinel 限流 | 回答"这台机器还能处理多少请求"，保护服务，低开销 |
| Sentinel 集群限流 | 回答"整个集群还能处理多少请求"，介于两者之间 |
| 生产最佳实践 | Sentinel 做接口保护 + Redis 做业务级精确限制，分层互补 |
