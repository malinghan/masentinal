# Sentinel 知识图谱

## 一、来源

### 1.1 诞生背景

**问题起源：微服务雪崩效应**

在分布式微服务架构中，一个用户请求可能需要调用多个服务才能完成。当某个下游服务出现故障或响应变慢时，会导致：
- 调用方线程阻塞等待
- 线程池资源耗尽
- 故障向上游传播
- 最终整个系统崩溃

这就是"雪崩效应"——一个小故障引发系统性灾难。

**阿里巴巴的实战需求**

阿里巴巴在双十一大促中面临极端流量场景：
- 2012-2013年：双十一流量暴增，系统频繁被打垮
- 秒杀场景：瞬时流量是平时的数百倍
- 消息削峰：上游流量突发，下游处理能力有限
- 依赖隔离：核心服务不能被非核心服务拖垮

阿里内部从 2012 年开始沉淀流量控制和熔断降级的技术方案，经过近 10 年双十一实战打磨，最终在 **2018 年 7 月**将其开源，命名为 **Sentinel**。

### 1.2 竞品演进时间线

```
2012.11  Netflix Hystrix 开源
         └── 首个成熟的熔断降级库
         └── 线程池隔离 + 信号量隔离
         └── 熔断器模式实现

2013     Google Guava RateLimiter
         └── 单机限流工具类
         └── 基于令牌桶算法
         └── 轻量级，但功能单一

2017     Resilience4j 首次发布
         └── 受 Hystrix 启发
         └── 专为 Java 8 函数式编程设计
         └── 轻量级，无外部依赖

2018.07  阿里巴巴 Sentinel 开源
         └── 从双十一实战中沉淀
         └── 更丰富的流控策略
         └── 实时监控 Dashboard
         └── 原生支持集群限流

2018.11  Netflix 宣布 Hystrix 停止维护
         └── 进入维护模式，不再开发新功能
         └── 官方推荐迁移到 Resilience4j

2020+    Spring Cloud 移除 Hystrix
         └── Spring Cloud 2021.0.1 正式移除
         └── 官方推荐 Resilience4j 或 Sentinel
```

**关键转折点**：
- [Hystrix 在 2012 年开创了熔断降级的先河](https://techcrunch.com/2012/11/26/netflix-releases-hystrix-a-service-for-making-apps-in-the-cloud-more-resilient/)
- [2018 年 Hystrix 停止维护后](https://www.cnblogs.com/moonlight-lin/p/14204536.html)，市场出现真空
- Sentinel 和 Resilience4j 成为主流替代方案
- [Sentinel 承接了阿里巴巴近 10 年双十一大促的核心场景](https://juejin.cn/post/7078573659278802952)

### 1.3 Sentinel 的差异化优势

相比 Hystrix：
- **流控维度更丰富**：QPS、并发线程数、慢调用比例、异常比例、系统负载
- **实时监控**：Dashboard 可视化配置和监控
- **集群限流**：原生支持分布式限流
- **动态规则**：支持 Nacos/Apollo 等配置中心推送规则

相比 Resilience4j：
- **更强的流控能力**：热点参数限流、系统自适应保护
- **生产级监控**：Dashboard + 实时指标
- **Spring Cloud Alibaba 生态**：与 Nacos、Dubbo 深度集成

---

## 二、使用方法与应用场景

### 2.1 核心解决的问题

| 问题 | Sentinel 方案 | 典型场景 |
|------|--------------|---------|
| 流量过大打垮服务 | 流量控制 | 秒杀、大促、爬虫防护 |
| 下游故障传播 | 熔断降级 | 依赖服务超时、异常 |
| 热点数据击穿 | 热点参数限流 | 热门商品、明星微博 |
| 系统负载过高 | 系统自适应保护 | CPU/Load 飙升 |
| 恶意调用 | 授权规则 | 黑白名单、来源控制 |

### 2.2 基本使用方式

**方式一：注解方式（推荐）**
```java
@SentinelResource(value = "getUserInfo", blockHandler = "handleBlock")
public User getUserInfo(Long userId) {
    return userService.getById(userId);
}

public User handleBlock(Long userId, BlockException ex) {
    return User.defaultUser(); // 降级逻辑
}
```

**方式二：编程方式**
```java
Entry entry = null;
try {
    entry = SphU.entry("resourceName");
    // 业务逻辑
} catch (BlockException ex) {
    // 被限流/熔断
} finally {
    if (entry != null) {
        entry.exit();
    }
}
```

**方式三：Spring Cloud 自动埋点**
```yaml
spring:
  cloud:
    sentinel:
      transport:
        dashboard: localhost:8080
```
所有 HTTP 请求自动被保护，资源名为 `HTTP Method:URL`。

### 2.3 典型应用场景

**场景1：秒杀系统**
```
问题：瞬时 10 万 QPS 涌入，系统只能处理 1000 QPS
方案：流控规则限制 QPS=1000，超出部分快速失败返回"请稍后重试"
```

**场景2：依赖服务熔断**
```
问题：支付服务超时，导致订单服务线程池耗尽
方案：熔断规则监控慢调用比例，超过 50% 自动熔断，快速失败
```

**场景3：热点商品保护**
```
问题：iPhone 新品上架，单个商品 ID 被疯狂查询
方案：热点参数限流，针对特定商品 ID 单独限流
```

**场景4：系统过载保护**
```
问题：突发流量导致 CPU 100%，系统卡死
方案：系统规则监控 CPU 使用率，超过 90% 自动拒绝新请求
```

---

## 三、基本概念清单（按学习顺序）

### 3.1 资源（Resource）
你想保护的东西：一个方法、一个 URL、一段代码。

### 3.2 规则（Rule）
判断条件：QPS > 100 就拒绝。

### 3.3 流量控制（Flow Control）
限制请求速率，防止系统被打垮。

### 3.4 熔断降级（Circuit Breaking）
当下游服务故障时，快速失败，避免雪崩。

### 3.5 热点参数限流（Hot Param Flow Control）
针对特定参数值进行限流（如热门商品 ID）。

### 3.6 系统自适应保护（System Adaptive Protection）
根据系统负载（CPU/Load/RT）自动限流。

### 3.7 授权规则（Authority Rule）
黑白名单控制，限制调用来源。

### 3.8 集群限流（Cluster Flow Control）
分布式场景下，多台机器共享限流配额。

---

## 四、内部细节

### 4.1 流量控制（Flow Control）

**核心模型**
```
请求 → [资源 Resource] → [流控规则判断] → 放行 / 抛 FlowException
```

**流控规则的 5 个核心字段**
```java
FlowRule rule = new FlowRule("resourceName")
    .setCount(100)              // 阈值：100
    .setGrade(RuleConstant.FLOW_GRADE_QPS)  // 类型：QPS
    .setLimitApp("default")     // 来源：所有
    .setStrategy(RuleConstant.STRATEGY_DIRECT)  // 模式：直接
    .setControlBehavior(RuleConstant.CONTROL_BEHAVIOR_DEFAULT); // 效果：快速失败
```

**三种流控模式**
```
直接模式：当前资源达到阈值就限流
关联模式：关联资源达到阈值，限流当前资源（如写操作影响读操作）
链路模式：只统计从指定入口进来的流量
```

**三种流控效果**
```
快速失败：直接抛 FlowException
Warm Up：冷启动预热，阈值从 threshold/3 逐渐升到 threshold
排队等待：匀速通过，超时才拒绝（削峰填谷）
```

**决策树**
```
触发流控规则
    ↓
流控效果?
├── 快速失败 → 直接抛 FlowException
├── Warm Up  → 冷启动预热，逐渐放量
└── 排队等待 → 匀速通过，超时才拒绝
```

---

### 4.2 熔断降级（Circuit Breaking）

**熔断状态机（最重要）**
```
CLOSED ──(达到阈值)──→ OPEN
  ↑                      │
  │                   (休眠期结束)
  │                      ↓
  └──(探测成功)──── HALF_OPEN
                    (探测失败 → 回 OPEN)
```

- **CLOSED**：正常放行，统计指标
- **OPEN**：全部拒绝，快速失败
- **HALF_OPEN**：放一个请求探测，成功则恢复，失败则回到 OPEN

**三种熔断策略**
```java
慢调用比例：RT > 500ms 的请求占比 > 50%，触发熔断
异常比例：异常请求占比 > 50%，触发熔断
异常数：1 分钟内异常数 > 10，触发熔断
```

**熔断规则配置**
```java
DegradeRule rule = new DegradeRule("resourceName")
    .setGrade(RuleConstant.DEGRADE_GRADE_RT)  // 慢调用比例
    .setCount(500)              // RT 阈值 500ms
    .setSlowRatioThreshold(0.5) // 慢调用比例 50%
    .setMinRequestAmount(5)     // 最小请求数 5
    .setStatIntervalMs(1000)    // 统计时长 1 秒
    .setTimeWindow(10);         // 熔断时长 10 秒
```

---

### 4.3 热点参数限流（Hot Param Flow Control）

**使用场景**
```
商品详情页：/api/product?id=123
  └── 热门商品 id=123 被疯狂访问
  └── 普通商品 id=456 访问正常
  └── 需要针对 id=123 单独限流
```

**配置方式**
```java
ParamFlowRule rule = new ParamFlowRule("resourceName")
    .setParamIdx(0)             // 参数索引：第 0 个参数
    .setCount(10)               // 默认阈值：10 QPS
    .setParamFlowItemList(Arrays.asList(
        new ParamFlowItem().setObject("123").setCount(5)  // id=123 限流 5 QPS
    ));
```

**注解方式**
```java
@SentinelResource(value = "getProduct", blockHandler = "handleBlock")
public Product getProduct(@RequestParam Long id) {
    return productService.getById(id);
}
```

---

### 4.4 系统自适应保护（System Adaptive Protection）

**五个系统指标**
```
Load：系统负载（仅 Linux）
CPU：CPU 使用率
RT：所有入口流量的平均响应时间
线程数：所有入口流量的并发线程数
入口 QPS：所有入口流量的 QPS
```

**自适应算法（BBR 思想）**
```
当系统指标超过阈值时，自动拒绝新请求
保护系统不被打垮，等待恢复
```

**配置示例**
```java
SystemRule rule = new SystemRule()
    .setHighestSystemLoad(8.0)  // Load > 8.0 触发保护
    .setHighestCpuUsage(0.9);   // CPU > 90% 触发保护
```

---

### 4.5 授权规则（Authority Rule）

**黑白名单控制**
```
白名单：只允许指定来源访问
黑名单：拒绝指定来源访问
```

**配置方式**
```java
AuthorityRule rule = new AuthorityRule()
    .setResource("resourceName")
    .setStrategy(RuleConstant.AUTHORITY_WHITE)  // 白名单模式
    .setLimitApp("appA,appB");  // 只允许 appA 和 appB 访问
```

**来源解析器**
```java
@Component
public class MyRequestOriginParser implements RequestOriginParser {
    @Override
    public String parseOrigin(HttpServletRequest request) {
        return request.getHeader("X-App-Name");  // 从 Header 解析来源
    }
}
```

---

### 4.6 集群限流（Cluster Flow Control）

**问题场景**
```
单机限流：每台机器 100 QPS → 10 台机器实际放 1000 QPS
集群限流：Token Server 统一发令牌 → 整个集群共享 100 QPS
```

**架构模式**
```
Token Server（令牌服务器）
    ↓ 发放令牌
Token Client（应用节点）
    ↓ 请求令牌
业务逻辑
```

**两种部署模式**
```
嵌入模式：某个应用节点同时充当 Token Server
独立模式：单独部署 Token Server 集群
```

**降级策略**
```
Token Server 不可用时，自动降级回单机限流
保证可用性 > 精确性
```

---

### 4.7 Slot Chain（内部原理）

**责任链模式**
```
NodeSelectorSlot   → 构建调用树
ClusterBuilderSlot → 统计数据归集
StatisticSlot      → 滑动窗口计数（核心）
FlowSlot           → 流控判断
DegradeSlot        → 熔断判断
AuthoritySlot      → 授权判断
SystemSlot         → 系统保护判断
```

每个请求都穿过这条链，任意一个 Slot 可以抛出 BlockException 终止请求。

**滑动窗口统计（StatisticSlot）**
```
时间窗口：1 秒分为 2 个 500ms 的小窗口
统计指标：通过 QPS、阻塞 QPS、异常 QPS、RT
数据结构：LeapArray（环形数组）
```

---

### 4.8 Spring 集成

**自动埋点（URL 级别）**
```
SentinelWebInterceptor 拦截所有 HTTP 请求
资源名 = HTTP Method:URL（如 GET:/api/user）
```

**手动埋点（方法级别）**
```java
@SentinelResource(value="资源名", blockHandler="xxx")
粒度更细，可以针对具体方法
```

**生产必备的 3 个扩展点**
```java
BlockExceptionHandler   // 统一处理被限流的 HTTP 请求，返回自定义 JSON
RequestOriginParser     // 解析请求来源（用于授权规则黑白名单）
UrlCleaner              // 合并 /api/user/123 → /api/user/{id}，避免资源爆炸
```

---

### 4.9 规则持久化

**问题**
```
默认规则存内存，重启丢失
```

**解决方案**
```
Pull 模式：应用主动拉取（文件/数据库） → 有延迟
Push 模式：Nacos 推送到应用          → 推荐，实时生效
```

**Nacos 集成示例**
```yaml
spring:
  cloud:
    sentinel:
      datasource:
        flow:
          nacos:
            server-addr: localhost:8848
            dataId: sentinel-flow-rules
            groupId: DEFAULT_GROUP
            rule-type: flow
```

---

## 五、学习路径

```
Week 1-3（入门）
  └── 资源、规则、流控、熔断

Week 4-6（进阶）
  └── 热点参数、系统保护、授权规则、Spring 集成

Week 7-9（高级）
  └── 规则持久化、集群限流、Slot Chain 源码
```

---

## 参考资料

- [Netflix Hystrix 开源（2012）](https://techcrunch.com/2012/11/26/netflix-releases-hystrix-a-service-for-making-apps-in-the-cloud-more-resilient/)
- [Hystrix 停止维护（2018）](https://www.cnblogs.com/moonlight-lin/p/14204536.html)
- [Sentinel 承接阿里双十一场景](https://juejin.cn/post/7078573659278802952)
- [Spring Cloud 移除 Netflix 组件](https://www.cnblogs.com/m13002622490/p/16111224.html)
- [Alibaba Sentinel GitHub](https://github.com/alibaba/sentinel)
