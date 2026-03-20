# Week 4：热点参数限流

> 所属阶段：阶段二 · 进阶（本阶段共 3 个单元，这是第 1 个）

## 学习目标

完成本单元后你应该能：
- 理解热点参数限流的使用场景
- 掌握 `@SentinelResource` 注解的用法
- 配置参数索引和参数例外项
- 用代码方式配置热点规则

---

## 知识点列表

- [ ] 热点参数限流的使用场景
- [ ] @SentinelResource 注解详解
- [ ] 参数索引与参数例外项配置
- [ ] 热点规则的编程配置方式
- [ ] 常见坑：参数类型匹配问题

---

## 知识点讲解

### 知识点 1：热点参数限流的使用场景

**一句话概括**：当某些特定参数值的请求量远超其他值时，针对这些"热点"单独限流。

**典型场景**：
- 电商秒杀：商品 ID 为爆款商品的请求量是普通商品的 100 倍
- 用户行为：某个用户 ID 的请求频率异常（爬虫、刷单）
- 地区流量：某个城市 ID 的请求突然暴增

**类比说明**：
> 普通限流是"整条马路限速 60km/h"，热点参数限流是"某辆车（特定参数值）单独限速，其他车不受影响"。

**逻辑关系图**：
```
请求 queryProduct(productId)
    ├── productId = "普通商品A"  → 正常通过（QPS 低）
    ├── productId = "普通商品B"  → 正常通过（QPS 低）
    └── productId = "爆款商品X"  → 单独限流（QPS 极高）
```

**官方文档**：https://github.com/alibaba/Sentinel/wiki/热点参数限流

---

### 知识点 2：@SentinelResource 注解详解

**一句话概括**：注解方式比手写 `SphU.entry()` 更简洁，自动处理资源定义和异常。

**注解核心属性**：

| 属性 | 含义 |
|------|------|
| `value` | 资源名称（必填） |
| `blockHandler` | 被限流/熔断时调用的方法名（同类中） |
| `blockHandlerClass` | blockHandler 所在的类（跨类时使用） |
| `fallback` | 业务异常时的降级方法名 |
| `fallbackClass` | fallback 所在的类 |
| `exceptionsToIgnore` | 不触发 fallback 的异常类型 |

**blockHandler vs fallback 的区别**：
```
blockHandler：只处理 BlockException（限流、熔断等 Sentinel 触发的异常）
fallback：处理所有业务异常（包括 BlockException）

优先级：blockHandler > fallback（两者都配时，BlockException 走 blockHandler）
```

**使用示例**：
```java
@SentinelResource(
    value = "queryProduct",
    blockHandler = "queryProductBlock",    // 限流时调用
    fallback = "queryProductFallback"      // 业务异常时调用
)
public Product queryProduct(Long productId) {
    return productService.findById(productId);
}

// blockHandler 方法签名：参数列表 + BlockException，返回类型相同
public Product queryProductBlock(Long productId, BlockException e) {
    return Product.empty("服务繁忙，请稍后重试");
}

// fallback 方法签名：参数列表（可加 Throwable），返回类型相同
public Product queryProductFallback(Long productId, Throwable t) {
    return Product.empty("服务异常，返回默认数据");
}
```

**常见坑**：
- `blockHandler` 方法必须是 `public`，且参数列表末尾加 `BlockException`。
- `@SentinelResource` 需要 AOP 支持，方法必须通过 Spring Bean 调用，不能自调用（同类内部调用不走 AOP）。

**官方文档**：https://github.com/alibaba/Sentinel/wiki/注解支持

---

### 知识点 3：参数索引与参数例外项配置

**一句话概括**：参数索引指定对方法的第几个参数限流，例外项对特定参数值设置不同阈值。

**参数索引**：从 0 开始，`paramIdx=0` 表示第一个参数。

**参数例外项（ParamFlowItem）**：对某个特定参数值单独设置阈值，覆盖默认阈值。

**逻辑示意**：
```
queryProduct(Long productId) 的热点规则：
- 默认：productId 任意值，QPS 上限 10
- 例外项：productId = 1001（VIP商品），QPS 上限 100
- 例外项：productId = 9999（测试商品），QPS 上限 1
```

**编程配置**：
```java
ParamFlowRule rule = new ParamFlowRule("queryProduct")
    .setParamIdx(0)          // 对第 0 个参数（productId）限流
    .setCount(10);           // 默认 QPS 上限 10

// 添加例外项：productId=1001 时 QPS 上限 100
ParamFlowItem vipItem = new ParamFlowItem()
    .setObject("1001")
    .setClassType(String.class.getName())
    .setCount(100);

rule.setParamFlowItemList(Collections.singletonList(vipItem));
ParamFlowRuleManager.loadRules(Collections.singletonList(rule));
```

**官方文档**：https://github.com/alibaba/Sentinel/wiki/热点参数限流#参数例外项

---

### 知识点 4：热点规则的编程配置方式

**一句话概括**：用 `ParamFlowRuleManager.loadRules()` 加载规则，和 FlowRule 的方式一致。

```java
// 完整配置示例
ParamFlowRule rule = new ParamFlowRule();
rule.setResource("queryProduct");   // 资源名，必须和 @SentinelResource value 一致
rule.setParamIdx(0);                // 对第 0 个参数限流
rule.setGrade(RuleConstant.FLOW_GRADE_QPS); // 按 QPS 限流
rule.setCount(5);                   // 默认每秒最多 5 次
rule.setBurstCount(2);              // 允许突发流量，额外允许 2 次

ParamFlowRuleManager.loadRules(Collections.singletonList(rule));
```

**注意**：热点参数限流只支持 `@SentinelResource` 注解方式或手动 `SphU.entry(resource, EntryType.IN, 1, paramValue)` 传参方式，普通的 `SphU.entry(resource)` 不会触发热点规则。

**官方文档**：https://github.com/alibaba/Sentinel/wiki/热点参数限流#代码配置

---

### 知识点 5：常见坑——参数类型匹配问题

**坑 1：例外项的 classType 必须和实际参数类型完全匹配**

```java
// 错误：参数是 Long，但例外项写的是 String
ParamFlowItem item = new ParamFlowItem()
    .setObject("1001")
    .setClassType(String.class.getName()); // 如果实际参数是 Long，这里要写 Long

// 正确：参数是 Long
ParamFlowItem item = new ParamFlowItem()
    .setObject(1001L)
    .setClassType(Long.class.getName());
```

**坑 2：基本类型 vs 包装类型**

Dashboard 上配置例外项时，参数类型选 `int` 还是 `Integer` 会影响匹配结果。建议统一用包装类型。

**坑 3：热点规则不生效**

检查是否通过 `SphU.entry` 传入了参数值：
```java
// 必须这样传参，热点规则才能拿到参数值
SphU.entry("queryProduct", EntryType.IN, 1, productId);
```

**官方文档**：https://github.com/alibaba/Sentinel/wiki/热点参数限流#注意事项

---

## Demo

见 `demos/demo_week4_1.java` — 演示热点参数限流，包括默认阈值和例外项的不同行为。

---

## 本单元小结

掌握了本单元内容，你应该能够：
- [ ] 说出热点参数限流和普通限流的区别
- [ ] 正确使用 `@SentinelResource` 注解并配置 blockHandler
- [ ] 配置参数例外项对特定值设置不同阈值
- [ ] 排查热点规则不生效的常见原因

## 完成打标
- [ ] Week 4 学习完成
- [ ] Demo 全部运行通过
- [ ] 小结自测通过
