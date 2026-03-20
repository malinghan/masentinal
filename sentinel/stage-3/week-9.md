# Week 9：源码分析与生产实践

> 所属阶段：阶段三 · 高级（本阶段共 3 个单元，这是第 3 个）

## 学习目标

完成本单元后你应该能：
- 理解 Slot Chain 责任链的源码结构
- 理解滑动窗口统计的实现原理
- 理解 FlowSlot 流控判断的核心逻辑
- 掌握生产环境最佳实践和常见问题排查
- 能够自定义 Slot 扩展 Sentinel 能力

---

## 知识点列表

- [ ] Slot Chain 责任链源码走读
- [ ] StatisticSlot 滑动窗口统计原理
- [ ] FlowSlot 流控判断逻辑
- [ ] 生产环境最佳实践与常见问题排查
- [ ] 自定义 Slot 扩展 Sentinel 能力

---

## 知识点讲解

### 知识点 1：Slot Chain 责任链源码走读

**一句话概括**：Slot Chain 是一个标准的责任链模式，每个 Slot 负责一个功能，通过 SPI 机制加载。

**入口：SphU.entry()**

```java
// SphU.entry() 最终调用 CtSph.entryWithPriority()
public Entry entry(String name, ...) throws BlockException {
    // 1. 获取或创建 ProcessorSlotChain
    ProcessorSlot<Object> chain = lookProcessChain(resourceWrapper);
    // 2. 执行 Slot Chain
    chain.entry(context, resourceWrapper, null, count, prioritized, args);
    // 3. 返回 Entry（用于后续 exit）
    return new CtEntry(resourceWrapper, chain, context);
}
```

**Slot Chain 的构建（SPI 机制）**：
```java
// DefaultSlotChainBuilder 通过 SPI 加载所有 Slot
// META-INF/services/com.alibaba.csp.sentinel.slotchain.ProcessorSlot
// 文件内容（按顺序）：
// com.alibaba.csp.sentinel.slots.nodeselector.NodeSelectorSlot
// com.alibaba.csp.sentinel.slots.clusterbuilder.ClusterBuilderSlot
// com.alibaba.csp.sentinel.slots.logger.LogSlot
// com.alibaba.csp.sentinel.slots.statistic.StatisticSlot
// com.alibaba.csp.sentinel.slots.block.authority.AuthoritySlot
// com.alibaba.csp.sentinel.slots.system.SystemSlot
// com.alibaba.csp.sentinel.slots.block.flow.FlowSlot
// com.alibaba.csp.sentinel.slots.block.degrade.DegradeSlot
```

**Slot 执行流程**：
```
chain.entry()
    ↓
NodeSelectorSlot.entry()   → 构建调用树节点
    ↓ fireEntry()
ClusterBuilderSlot.entry() → 构建集群统计节点
    ↓ fireEntry()
StatisticSlot.entry()      → 统计 QPS/RT/线程数（先 fireEntry，后统计）
    ↓ fireEntry()
AuthoritySlot.entry()      → 检查授权规则
    ↓ fireEntry()
SystemSlot.entry()         → 检查系统保护规则
    ↓ fireEntry()
FlowSlot.entry()           → 检查流控规则
    ↓ fireEntry()
DegradeSlot.entry()        → 检查熔断规则
    ↓ 全部通过
业务逻辑执行
```

**关键设计**：`StatisticSlot` 先调用 `fireEntry()` 让后续 Slot 检查，再根据结果统计数据。这样被拒绝的请求也会被统计到 `blockQps` 中。

**官方文档**：https://github.com/alibaba/Sentinel/wiki/Sentinel-核心类解析

---

### 知识点 2：StatisticSlot 滑动窗口统计原理

**一句话概括**：Sentinel 用 `LeapArray`（跳跃数组）实现滑动窗口，将时间切成小格子，统计每个格子内的数据。

**LeapArray 结构**：
```
时间轴（1秒统计窗口，分成 2 个格子，每格 500ms）：

|  格子0  |  格子1  |  格子0  |  格子1  |
|  0-500ms | 500-1000ms | 1000-1500ms | ...
     ↑
  当前时间落在哪个格子，就更新哪个格子的数据
```

**核心数据结构**：
```java
public abstract class LeapArray<T> {
    protected int windowLengthInMs;  // 每个格子的时长（ms）
    protected int sampleCount;       // 格子数量
    protected int intervalInMs;      // 总统计窗口时长（ms）
    protected AtomicReferenceArray<WindowWrap<T>> array; // 格子数组
}
```

**滑动窗口的"滑动"**：
```
时间推进时，旧格子被复用（清零后重新统计）
不是真正地移动数组，而是通过时间戳判断格子是否过期

当前时间 t 对应的格子索引 = (t / windowLengthInMs) % sampleCount
如果格子的时间戳不是当前窗口的，说明已过期，清零重用
```

**类比说明**：
> 就像一个圆形跑道，有 N 个计时点。时间每过一个间隔，就移到下一个计时点重新计数，旧的计时点数据自动被覆盖。

**统计的数据类型（MetricBucket）**：
```java
// 每个格子存储的统计数据
public class MetricBucket {
    private LongAdder[] counters;  // 各类计数器
    // PASS: 通过的请求数
    // BLOCK: 被拒绝的请求数
    // EXCEPTION: 异常请求数
    // SUCCESS: 成功请求数
    // RT: 响应时间总和
    // OCCUPIED_PASS: 预占通过数（排队等待用）
}
```

**官方文档**：https://github.com/alibaba/Sentinel/wiki/Sentinel-核心类解析#统计结构

---

### 知识点 3：FlowSlot 流控判断逻辑

**一句话概括**：FlowSlot 遍历资源的所有流控规则，任一规则触发就抛 FlowException。

**核心源码逻辑**：
```java
// FlowSlot.checkFlow()
public void checkFlow(ResourceWrapper resource, Context context, DefaultNode node, int count, boolean prioritized)
        throws BlockException {
    // 获取该资源的所有流控规则
    List<FlowRule> rules = FlowRuleManager.getRules(resource.getName());
    if (rules != null) {
        for (FlowRule rule : rules) {
            // 逐条检查规则
            if (!rule.passCheck(context, node, count, args)) {
                throw new FlowException(rule.getLimitApp(), rule);
            }
        }
    }
}
```

**FlowRule.passCheck() 的判断流程**：
```
passCheck()
    ↓
1. 检查 limitApp（来源匹配）
    ↓
2. 根据 strategy 选择统计节点
   - DIRECT: 当前资源节点
   - RELATE: 关联资源节点
   - CHAIN: 入口节点
    ↓
3. 根据 grade 获取当前值
   - QPS: node.passQps()
   - THREAD: node.curThreadNum()
    ↓
4. 根据 controlBehavior 判断
   - DEFAULT: 当前值 >= count → 拒绝
   - WARM_UP: 当前值 >= 预热阈值 → 拒绝
   - RATE_LIMITER: 计算等待时间，超时则拒绝
```

**官方文档**：https://github.com/alibaba/Sentinel/wiki/Sentinel-核心类解析#flowslot

---

### 知识点 4：生产环境最佳实践与常见问题排查

**最佳实践清单**：

**1. 资源命名规范**
```
推荐：使用有意义的业务名称，而不是 URL
好：  "queryOrderById", "createOrder"
差：  "/api/order/1", "method_123"
```

**2. 必须配置 UrlCleaner**
```java
// 防止路径参数导致资源数量爆炸
originUrl.replaceAll("/\\d+", "/{id}")
```

**3. 规则持久化（生产必须）**
```yaml
# 必须配置 Nacos 或其他配置中心
spring.cloud.sentinel.datasource.flow-rules.nacos: ...
```

**4. 合理设置阈值**
```
初始阈值 = 压测峰值 QPS × 0.8（留 20% 余量）
熔断阈值 = 慢调用比例 > 50%，RT > 正常值 × 3
```

**5. 监控告警**
```
接入 Prometheus + Grafana 监控 Sentinel 指标
关键指标：blockQps、passQps、rt、exceptionQps
```

---

**常见问题排查**：

| 问题 | 可能原因 | 排查方法 |
|------|----------|----------|
| 规则不生效 | 资源名不匹配 | 打印 `FlowRuleManager.getRules(resourceName)` |
| Dashboard 看不到应用 | 应用没有流量触发 | 发一个请求后再看 |
| 重启后规则丢失 | 未配置持久化 | 接入 Nacos 数据源 |
| 热点规则不生效 | 没有传参数值 | 检查 `SphU.entry` 是否传了第 4 个参数 |
| 链路模式不生效 | web-context-unify 未关闭 | 设置 `web-context-unify: false` |
| 熔断后不恢复 | timeWindow 设置过长 | 检查 DegradeRule.timeWindow 配置 |

**官方文档**：https://github.com/alibaba/Sentinel/wiki/FAQ

---

### 知识点 5：自定义 Slot 扩展 Sentinel 能力

**一句话概括**：通过 SPI 机制注册自定义 Slot，可以在 Slot Chain 中插入自己的逻辑（如自定义监控、日志、限流策略）。

**实现步骤**：

**1. 实现 AbstractLinkedProcessorSlot**：
```java
@Spi(order = Constants.ORDER_FLOW_SLOT - 10) // 在 FlowSlot 之前执行
public class MyCustomSlot extends AbstractLinkedProcessorSlot<DefaultNode> {

    @Override
    public void entry(Context context, ResourceWrapper resourceWrapper,
                      DefaultNode node, int count, boolean prioritized, Object... args)
            throws Throwable {
        // 自定义逻辑：例如记录请求日志
        String resource = resourceWrapper.getName();
        String origin = context.getOrigin();
        System.out.println("请求进入资源: " + resource + ", 来源: " + origin);

        // 必须调用 fireEntry，否则后续 Slot 不会执行
        fireEntry(context, resourceWrapper, node, count, prioritized, args);
    }

    @Override
    public void exit(Context context, ResourceWrapper resourceWrapper,
                     int count, Object... args) {
        // 请求退出时的逻辑（如记录响应时间）
        fireExit(context, resourceWrapper, count, args);
    }
}
```

**2. 注册 SPI**：

在 `resources/META-INF/services/` 目录下创建文件：
```
文件名：com.alibaba.csp.sentinel.slotchain.ProcessorSlot
内容：com.example.MyCustomSlot
```

**3. 控制执行顺序**：
```java
// @Spi 注解的 order 值越小，越先执行
// 参考各内置 Slot 的 order 值：
// NodeSelectorSlot:   -10000
// ClusterBuilderSlot: -9000
// StatisticSlot:      -7000
// AuthoritySlot:      -6000
// SystemSlot:         -5000
// FlowSlot:           -2000
// DegradeSlot:        -1000
```

**常见扩展场景**：
- 自定义监控：将 Sentinel 统计数据上报到自己的监控系统
- 自定义限流策略：实现基于用户等级的差异化限流
- 请求染色：根据请求特征打标，配合链路追踪使用

**官方文档**：https://github.com/alibaba/Sentinel/wiki/Sentinel-核心类解析#processorslot

---

## Demo

见 `demos/demo_week9_1.java` — 演示自定义 Slot 的实现和注册。

---

## 本单元小结

掌握了本单元内容，你应该能够：
- [ ] 描述 Slot Chain 的执行顺序和每个 Slot 的职责
- [ ] 解释 LeapArray 滑动窗口的实现原理
- [ ] 排查生产环境中 Sentinel 规则不生效的常见问题
- [ ] 实现并注册一个自定义 Slot

## 完成打标
- [ ] Week 9 学习完成
- [ ] Demo 全部运行通过
- [ ] 小结自测通过

---

## 恭喜完成全部学习！

完成 9 周学习后，你应该能够：
- 在生产环境中独立部署和配置 Sentinel
- 根据业务场景选择合适的流控和熔断策略
- 集成 Nacos 实现规则动态推送
- 排查 Sentinel 相关的生产问题
- 阅读 Sentinel 源码并进行扩展开发
