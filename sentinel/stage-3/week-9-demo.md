# Week 9 Demo：源码分析与生产实践

## 一、Demo 总览

| Demo | 文件 | 覆盖知识点 |
|------|------|-----------|
| Demo 1 | `DemoWeek9SlotChain.java` | Slot Chain 执行流程可观测 |
| Demo 2 | `DemoWeek9SlidingWindow.java` | 滑动窗口统计可视化 |
| Demo 3 | `DemoWeek9FlowSlot.java` | FlowSlot 三种流控效果对比 |
| Demo 4 | `DemoWeek9Troubleshoot.java` | 生产问题排查工具 |
| Demo 5 | `DemoWeek9CustomSlot.java` | 自定义 Slot 差异化限流 |
| Slot | `RequestLoggingSlot.java` | 自定义 Slot：请求日志 |
| Slot | `MetricsReportSlot.java` | 自定义 Slot：指标上报 |
| Slot | `UserGradeSlot.java`（内嵌） | 自定义 Slot：差异化限流 |

所有自定义 Slot 已通过 SPI 注册：
`resources/META-INF/services/com.alibaba.csp.sentinel.slotchain.ProcessorSlot`

---

## 二、Slot Chain 执行顺序（完整版）

运行任意 Demo 前，先理解整条链的执行顺序：

```
SphU.entry("resource")
        │
        ▼
NodeSelectorSlot   (order=-10000)  构建调用树节点
        │
        ▼
ClusterBuilderSlot (order=-9000)   归集统计节点
        │
        ▼
StatisticSlot      (order=-7000)   滑动窗口计数（先 fireEntry，后统计）
        │
        ▼
RequestLoggingSlot (order=-6500) ← 自定义：打印请求日志
        │
        ▼
AuthoritySlot      (order=-6000)   授权规则检查
        │
        ▼
SystemSlot         (order=-5000)   系统保护检查
        │
        ▼
MetricsReportSlot  (order=-3000) ← 自定义：指标上报
        │
        ▼
UserGradeSlot      (order=-2500) ← 自定义：差异化限流
        │
        ▼
FlowSlot           (order=-2000)   流控规则检查
        │
        ▼
DegradeSlot        (order=-1000)   熔断规则检查
        │
        ▼
      业务逻辑
```

**关键设计**：`StatisticSlot` 先调用 `fireEntry()` 让后续 Slot 检查，再根据结果统计。被拒绝的请求也会被统计到 `blockQps`。

---

## 三、Demo 1：Slot Chain 执行流程可观测

### 3.1 目标

通过 `RequestLoggingSlot` 让每个请求穿过 Slot Chain 的过程变得可见。

### 3.2 运行

```bash
mvn exec:java -Dexec.mainClass="com.malinghan.masentinal.stage3.demos.DemoWeek9SlotChain"
```

### 3.3 预期输出

```
=== Week 9 Demo 1: Slot Chain 执行流程 ===

规则已加载：slotChainDemo QPS=3
观察每个请求穿过 Slot Chain 的日志输出

────────────────────────────────────────────────────────────

[主线程] 发送第 1 个请求
[10:23:01.001] [RequestLoggingSlot] → 进入 | resource=slotChainDemo         origin=default type=IN
[10:23:01.002] [RequestLoggingSlot] ✓ 放行 | resource=slotChainDemo
[主线程] ✓ 业务逻辑执行
[10:23:01.003] [RequestLoggingSlot] ← 退出 | resource=slotChainDemo
────────────────────────────────────────────────────────────

[主线程] 发送第 4 个请求
[10:23:01.010] [RequestLoggingSlot] → 进入 | resource=slotChainDemo         origin=default type=IN
[10:23:01.010] [RequestLoggingSlot] ✗ 拒绝 | resource=slotChainDemo         reason=FlowException
[主线程] ✗ 请求被限流: FlowException
────────────────────────────────────────────────────────────
```

### 3.4 观察要点

1. **每个请求都打印进入日志**：说明 `RequestLoggingSlot` 在 `FlowSlot` 之前执行
2. **被限流的请求**：`RequestLoggingSlot` 捕获到 `FlowException`，打印拒绝日志
3. **正常请求**：打印退出日志；被限流的请求不会打印退出日志（因为 `exit()` 不会被调用）
4. **`fireEntry()` 是关键**：不调用则后续 Slot 不执行；捕获异常后必须重新抛出

---

## 四、Demo 2：滑动窗口统计可视化

### 4.1 目标

直观展示 `LeapArray` 滑动窗口的统计数据，理解"滑动"的含义。

### 4.2 LeapArray 原理图

```
时间轴（1秒窗口，2个格子，每格500ms）：

 格子0        格子1        格子0        格子1
[0~500ms]  [500~1000ms] [1000~1500ms] [1500~2000ms]
    ↑
  当前时间落在哪个格子，就更新哪个格子
  旧格子被复用（清零后重新统计）
  不是真正移动数组，而是通过时间戳判断是否过期

格子索引 = (currentTime / 500ms) % 2
```

### 4.3 运行

```bash
mvn exec:java -Dexec.mainClass="com.malinghan.masentinal.stage3.demos.DemoWeek9SlidingWindow"
```

### 4.4 预期输出

```
=== Week 9 Demo 2: 滑动窗口统计可视化 ===

规则：QPS=5
操作：每轮发送 10 个请求，观察滑动窗口统计变化

【第一轮】发送 10 个请求
  发送 10 个请求 → 通过 5，限流 5

[第一轮结束后] 滑动窗口统计：
  指标                    当前值  说明
  ──────────────────────────────────────────────────
  passQps                    5.0  (最近 1 秒通过的 QPS)
  blockQps                   5.0  (最近 1 秒被限流的 QPS)
  totalQps                  10.0  (最近 1 秒总 QPS)
  avgRt                      0.1  (最近 1 秒平均 RT ms)
  curThreadNum                 0  (当前并发线程数)

  时间格子明细（最近几个格子）：
  时间戳             pass    block       rt
  ─────────────────────────────────────────────
  1711123381000         5        5        0

等待 1 秒（窗口滑动）...

[等待 1 秒后（窗口已滑动）] 滑动窗口统计：
  passQps                    0.0  (最近 1 秒通过的 QPS)   ← 清零了！
  blockQps                   0.0  (最近 1 秒被限流的 QPS)
  totalQps                   0.0  (最近 1 秒总 QPS)
```

### 4.5 观察要点

1. **等待 1 秒后数据清零**：窗口滑过，旧格子被复用，数据归零
2. **`passQps + blockQps = totalQps`**：所有请求都被统计
3. **时间格子明细**：每个格子只保留最近 500ms 的数据

---

## 五、Demo 3：FlowSlot 三种流控效果对比

### 5.1 目标

通过实际运行，对比三种 `controlBehavior` 的行为差异。

### 5.2 运行

```bash
mvn exec:java -Dexec.mainClass="com.malinghan.masentinal.stage3.demos.DemoWeek9FlowSlot"
```

### 5.3 三种效果对比

**演示1：快速失败（controlBehavior=0）**

```
规则：QPS=3，超出立即拒绝
──────────────────────────────────────────────────
  [1] ✓ 通过  耗时=0ms
  [2] ✓ 通过  耗时=0ms
  [3] ✓ 通过  耗时=0ms
  [4] ✗ 拒绝  耗时=0ms（立即返回，无等待）
  [5] ✗ 拒绝  耗时=0ms（立即返回，无等待）
  [6] ✗ 拒绝  耗时=0ms（立即返回，无等待）
结论：超出 QPS=3 的请求立即被拒绝，耗时接近 0ms
```

**演示2：Warm Up 预热（controlBehavior=1）**

```
规则：QPS=9，预热时间=3s，冷启动阈值=9/3=3
──────────────────────────────────────────────────
  第 1 秒：通过=3，拒绝=6（预热中，阈值约为 3）
  第 2 秒：通过=6，拒绝=3（预热中，阈值约为 6）
  第 3 秒：通过=8，拒绝=1（预热接近完成）
  第 4 秒：通过=9，拒绝=0（预热完成，满速运行）
结论：第 1 秒只放 ~3 个，随着预热完成逐渐放到 9 个
```

**演示3：匀速排队（controlBehavior=2）**

```
规则：QPS=2，最大等待=2000ms
效果：每 500ms 放一个请求，超过 2000ms 等待则拒绝
──────────────────────────────────────────────────
  [1] ✓ 通过  等待=0ms（排队后放行）
  [2] ✓ 通过  等待=500ms（排队后放行）
  [3] ✓ 通过  等待=1000ms（排队后放行）
  [4] ✓ 通过  等待=1500ms（排队后放行）
  [5] ✗ 拒绝  等待=2000ms（超过 2000ms 上限）
  [6] ✗ 拒绝  等待=2000ms（超过 2000ms 上限）
总耗时：2100ms
结论：请求被匀速放行（每 500ms 一个），超时的请求被拒绝
```

### 5.4 选型建议

| 场景 | 推荐效果 | 原因 |
|------|---------|------|
| 接口保护，超出直接拒绝 | 快速失败 | 响应最快，不占用线程 |
| 服务刚启动，缓存未预热 | Warm Up | 避免冷启动时被打垮 |
| 消息队列消费，削峰填谷 | 排队等待 | 匀速处理，不丢消息 |

---

## 六、Demo 4：生产问题排查

### 6.1 运行

```bash
mvn exec:java -Dexec.mainClass="com.malinghan.masentinal.stage3.demos.DemoWeek9Troubleshoot"
```

### 6.2 问题1：规则不生效 —— 资源名不匹配

**现象**：配置了规则，但请求从不被限流。

**复现**：
```java
// 规则配置的资源名
FlowRule rule = new FlowRule("queryOrder");

// 代码中实际使用的资源名（多了空格）
SphU.entry("queryOrder ");  // ← 永远不会被限流
```

**排查方法**：
```java
// 打印所有规则，对比资源名
FlowRuleManager.getRules().forEach(r ->
    System.out.println("resource=\"" + r.getResource() + "\""));
```

**预期输出**：
```
当前所有流控规则：
  resource="queryOrder" count=1.0

// 对比代码中的资源名，发现不一致
```

**修复**：
```java
// 用常量定义资源名，避免手写字符串
public static final String RESOURCE_QUERY_ORDER = "queryOrder";
```

---

### 6.3 问题2：热点规则不生效 —— 未传参数值

**现象**：配置了热点参数规则，但请求从不被限流。

**原因**：
```java
// ✗ 错误：没有传参数值，热点规则无法匹配参数索引
SphU.entry("getProduct");

// ✓ 正确：第 4 个参数是热点参数值
SphU.entry("getProduct", EntryType.IN, 1, productId);
```

---

### 6.4 问题3：规则诊断报告

**预期输出**：
```
=== Sentinel 规则诊断报告 ===

[流控规则]
  resource                    grade    count   strategy     behavior
  ──────────────────────────────────────────────────────────────────────
  diagnosisDemo                 QPS      3.0       直接       快速失败

[熔断规则]
  （无熔断规则）

[资源统计]
  resource                    passQps   blockQps    avgRt
  ────────────────────────────────────────────────────────────
  diagnosisDemo                   3.0        5.0      0.0
```

---

### 6.5 问题4：熔断后不恢复 —— timeWindow 单位是秒

**常见错误**：
```java
// ✗ 错误：误以为是毫秒，实际是 60000 秒（约 16 小时）
rule.setTimeWindow(60000);

// ✓ 正确：10 秒后进入 HALF_OPEN 探测
rule.setTimeWindow(10);
```

**演示熔断恢复过程**：
```
步骤1：触发熔断（发送异常请求）
步骤2：验证熔断状态（请求应全部被拒绝）
  ✗ 被熔断拒绝: DegradeException
  ✗ 被熔断拒绝: DegradeException
  ✗ 被熔断拒绝: DegradeException

步骤3：等待 3 秒（timeWindow 结束，进入 HALF_OPEN）...

步骤4：发送探测请求（HALF_OPEN 状态，放一个请求进来）
  探测请求通过 → 熔断器恢复为 CLOSED

熔断状态机：CLOSED → OPEN → (timeWindow) → HALF_OPEN → CLOSED
```

---

### 6.6 生产问题速查表

| 问题现象 | 可能原因 | 排查命令/方法 |
|---------|---------|-------------|
| 规则不生效 | 资源名不匹配 | `FlowRuleManager.getRules()` 打印所有规则 |
| 热点规则不生效 | 未传参数值 | 检查 `SphU.entry` 第 4 个参数 |
| 链路模式不生效 | web-context-unify 未关闭 | 配置 `sentinel.web-context-unify=false` |
| 重启后规则丢失 | 未配置持久化 | 接入 Nacos 数据源（见 Week 7） |
| Dashboard 看不到应用 | 无流量触发 | 发一个请求后再刷新 Dashboard |
| 熔断后不恢复 | timeWindow 设置过大 | 检查 `DegradeRule.timeWindow`，单位是秒 |
| 集群限流不准确 | Token Server 不可用 | 检查 Token Server 连接状态 |

---

## 七、Demo 5：自定义 Slot —— 差异化限流

### 7.1 目标

实现内置规则无法做到的业务逻辑：根据用户等级差异化限流。

### 7.2 实现原理

```
请求进入 UserGradeSlot
        │
        ▼
读取 context.getOrigin()  ← 用户等级（vip / normal / unknown）
        │
        ▼
查询该等级的 QPS 阈值
  vip    → 10
  normal → 3
  unknown→ 1
        │
        ▼
当前秒计数 >= 阈值？
  是 → throw FlowException（拒绝）
  否 → counter++ → fireEntry()（放行）
```

### 7.3 运行

```bash
mvn exec:java -Dexec.mainClass="com.malinghan.masentinal.stage3.demos.DemoWeek9CustomSlot"
```

### 7.4 预期输出

```
=== Week 9 Demo 5: 自定义 Slot —— 差异化限流 ===

差异化限流规则（由 UserGradeSlot 实现）：
  VIP 用户：QPS=10
  普通用户：QPS=3
  未知用户：QPS=1

【测试 VIP 用户】发送 5 个请求（阈值=10，应全部通过）
  [vip][1] ✓ 通过
  [vip][2] ✓ 通过
  [vip][3] ✓ 通过
  [vip][4] ✓ 通过
  [vip][5] ✓ 通过
  统计：通过=5，限流=0

【测试普通用户】发送 5 个请求（阈值=3，应通过 3 个）
  [normal][1] ✓ 通过
  [normal][2] ✓ 通过
  [normal][3] ✓ 通过
  [normal][4] ✗ 限流
  [normal][5] ✗ 限流
  统计：通过=3，限流=2

【测试未知用户】发送 5 个请求（阈值=1，应通过 1 个）
  [unknown][1] ✓ 通过
  [unknown][2] ✗ 限流
  [unknown][3] ✗ 限流
  [unknown][4] ✗ 限流
  [unknown][5] ✗ 限流
  统计：通过=1，限流=4

[MetricsReportSlot] 累计指标：
  resource                    pass    block    total
  ───────────────────────────────────────────────────────
  userGradeDemo                  9       11       20
```

### 7.5 自定义 Slot 三要素

```java
// 1. 继承 AbstractLinkedProcessorSlot
@Spi(order = -2500)  // 2. 指定执行顺序
class MySlot extends AbstractLinkedProcessorSlot<DefaultNode> {

    @Override
    public void entry(...) throws Throwable {
        // 自定义逻辑

        fireEntry(...);  // 3. 必须调用，否则后续 Slot 不执行
    }

    @Override
    public void exit(...) {
        fireExit(...);   // 3. 必须调用，否则退出事件不传递
    }
}
```

### 7.6 SPI 注册

文件路径：`resources/META-INF/services/com.alibaba.csp.sentinel.slotchain.ProcessorSlot`

```
com.malinghan.masentinal.stage3.demos.DemoWeek9
com.malinghan.masentinal.stage3.demos.RequestLoggingSlot
com.malinghan.masentinal.stage3.demos.MetricsReportSlot
com.malinghan.masentinal.stage3.demos.UserGradeSlot
```

---

## 八、集成测试流程

### 8.1 环境准备

```bash
# 确认 Java 版本（需要 17+）
java -version

# 编译项目
cd /Users/malinghan/project/masentinal
mvn clean compile
```

### 8.2 按顺序运行所有 Demo

**Step 1：验证 Slot Chain 可观测性**
```bash
mvn exec:java -Dexec.mainClass="com.malinghan.masentinal.stage3.demos.DemoWeek9SlotChain"
```
验证点：
- [ ] 每个请求都打印 `[RequestLoggingSlot] → 进入` 日志
- [ ] 第 4、5 个请求打印 `✗ 拒绝` 日志
- [ ] 正常请求打印 `← 退出` 日志

---

**Step 2：验证滑动窗口统计**
```bash
mvn exec:java -Dexec.mainClass="com.malinghan.masentinal.stage3.demos.DemoWeek9SlidingWindow"
```
验证点：
- [ ] 第一轮：`passQps=5, blockQps=5`
- [ ] 等待 1 秒后：`passQps=0, blockQps=0`（窗口滑动，数据清零）
- [ ] 第二轮数据重新累积

---

**Step 3：验证三种流控效果**
```bash
mvn exec:java -Dexec.mainClass="com.malinghan.masentinal.stage3.demos.DemoWeek9FlowSlot"
```
验证点：
- [ ] 快速失败：超出阈值立即返回，耗时 ≈ 0ms
- [ ] Warm Up：第 1 秒通过数 ≈ count/3，逐渐升高
- [ ] 排队等待：请求按间隔放行，超时才拒绝

---

**Step 4：验证生产问题排查**
```bash
mvn exec:java -Dexec.mainClass="com.malinghan.masentinal.stage3.demos.DemoWeek9Troubleshoot"
```
验证点：
- [ ] 问题1：资源名不匹配时，规则永远不生效
- [ ] 问题3：诊断报告正确打印规则和统计数据
- [ ] 问题4：等待 timeWindow 后，熔断器恢复为 CLOSED

---

**Step 5：验证自定义 Slot 差异化限流**
```bash
mvn exec:java -Dexec.mainClass="com.malinghan.masentinal.stage3.demos.DemoWeek9CustomSlot"
```
验证点：
- [ ] VIP 用户 5 个请求全部通过
- [ ] 普通用户 5 个请求通过 3 个
- [ ] 未知用户 5 个请求通过 1 个
- [ ] `MetricsReportSlot` 打印累计指标

---

### 8.3 全量编译验证

```bash
mvn clean compile 2>&1 | tail -5
```

预期输出：
```
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
[INFO] ------------------------------------------------------------------------
```

---

## 九、源码阅读指引

完成 Demo 后，建议按以下顺序阅读 Sentinel 源码：

### 9.1 入口：SphU.entry()

```
com.alibaba.csp.sentinel.SphU
  └── entry(String name)
      └── Env.sph.entry(name, ...)
          └── CtSph.entryWithPriority()
              ├── lookProcessChain()   ← 获取或创建 Slot Chain
              └── chain.entry()        ← 执行 Slot Chain
```

### 9.2 Slot Chain 构建

```
com.alibaba.csp.sentinel.slots.DefaultSlotChainBuilder
  └── build()
      └── SpiLoader.of(ProcessorSlot.class).loadInstanceListSorted()
          └── 读取 META-INF/services/ProcessorSlot 文件
              └── 按 @Spi(order) 排序，链式连接
```

### 9.3 StatisticSlot 核心逻辑

```java
// StatisticSlot.entry() 的关键设计
public void entry(Context context, ResourceWrapper resourceWrapper,
                  DefaultNode node, int count, ...) throws Throwable {
    try {
        fireEntry(...);          // 先让后续 Slot 检查
        // 通过：统计 pass
        node.increaseThreadNum();
        node.addPassRequest(count);
    } catch (BlockException e) {
        // 被拒绝：统计 block
        node.increaseBlockQps(count);
        throw e;
    } catch (Throwable e) {
        // 业务异常：统计 exception
        node.increaseExceptionQps(count);
        throw e;
    }
}
```

### 9.4 LeapArray 滑动窗口

```
com.alibaba.csp.sentinel.slots.statistic.base.LeapArray
  ├── currentWindow()   ← 获取当前时间对应的格子
  ├── values()          ← 获取所有有效格子的数据
  └── WindowWrap        ← 格子包装类（时间戳 + 数据）
      └── MetricBucket  ← 格子内的统计数据
          └── LongAdder[] counters  ← PASS/BLOCK/RT 等计数器
```

---

## 十、学习检查清单

- [ ] 能描述 Slot Chain 的完整执行顺序（9 个 Slot）
- [ ] 理解 `StatisticSlot` 先 `fireEntry` 后统计的设计原因
- [ ] 能解释 `LeapArray` 滑动窗口的"滑动"原理
- [ ] 理解三种 `controlBehavior` 的适用场景
- [ ] 能排查"规则不生效"的常见原因
- [ ] 能实现并注册一个自定义 Slot
- [ ] 理解 `fireEntry()` 和 `fireExit()` 必须调用的原因

---

## 参考资料

- [Sentinel 核心类解析](https://github.com/alibaba/Sentinel/wiki/Sentinel-核心类解析)
- [Sentinel FAQ](https://github.com/alibaba/Sentinel/wiki/FAQ)
- [ProcessorSlot SPI 扩展](https://github.com/alibaba/Sentinel/wiki/Sentinel-核心类解析#processorslot)
