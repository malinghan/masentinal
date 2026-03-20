# Week 7：规则持久化与动态数据源

> 所属阶段：阶段三 · 高级（本阶段共 3 个单元，这是第 1 个）

## 学习目标

完成本单元后你应该能：
- 理解为什么需要规则持久化
- 理解 DataSource 扩展接口设计
- 集成 Nacos 实现动态规则推送
- 理解 Push 模式 vs Pull 模式的区别

---

## 知识点列表

- [ ] 为什么需要规则持久化（重启丢失问题）
- [ ] DataSource 扩展接口设计
- [ ] 集成 Nacos 实现动态规则推送
- [ ] 集成 Apollo / Zookeeper 方案对比
- [ ] Push 模式 vs Pull 模式

---

## 知识点讲解

### 知识点 1：为什么需要规则持久化

**一句话概括**：Sentinel 规则默认存在内存里，应用重启或 Dashboard 重启后规则全部丢失。

**问题场景**：
```
运维在 Dashboard 配置了限流规则
    ↓
应用发布重启
    ↓
规则消失，服务裸奔（无任何保护）
    ↓
流量高峰来临，服务被打垮
```

**三种持久化模式对比**：

| 模式 | 原理 | 优点 | 缺点 |
|------|------|------|------|
| 原始模式 | 规则存内存 | 无需配置 | 重启丢失 |
| Pull 模式 | 应用定时从配置中心拉取 | 实现简单 | 有延迟，不实时 |
| Push 模式 | 配置中心主动推送到应用 | 实时生效 | 需要改造 Dashboard |

**生产推荐**：Push 模式 + Nacos，规则变更实时推送，不依赖应用重启。

**官方文档**：https://github.com/alibaba/Sentinel/wiki/在生产环境中使用-Sentinel

---

### 知识点 2：DataSource 扩展接口设计

**一句话概括**：`ReadableDataSource` 是 Sentinel 规则数据源的抽象，实现它就能接入任意配置中心。

**核心接口**：
```java
// 可读数据源：从外部读取规则
public interface ReadableDataSource<S, T> {
    T loadConfig() throws Exception;           // 首次加载规则
    SentinelProperty<T> getProperty();         // 返回可监听的属性
}

// 可写数据源：将规则写回外部（Dashboard 推送时使用）
public interface WritableDataSource<T> {
    void write(T value) throws Exception;
}
```

**数据流向（Push 模式）**：
```
运维在 Dashboard 修改规则
    ↓
Dashboard 调用 WritableDataSource.write() 写入 Nacos
    ↓
Nacos 通知所有监听的应用
    ↓
应用的 ReadableDataSource 收到变更
    ↓
更新内存中的规则（FlowRuleManager.loadRules()）
    ↓
新规则立即生效
```

**官方文档**：https://github.com/alibaba/Sentinel/wiki/动态规则扩展

---

### 知识点 3：集成 Nacos 实现动态规则推送

**一句话概括**：引入 `sentinel-datasource-nacos`，配置 Nacos 地址和 dataId，规则自动同步。

**Maven 依赖**：
```xml
<dependency>
    <groupId>com.alibaba.csp</groupId>
    <artifactId>sentinel-datasource-nacos</artifactId>
    <version>1.8.6</version>
</dependency>
```

**application.yml 配置**：
```yaml
spring:
  cloud:
    sentinel:
      datasource:
        # 流控规则数据源（名称可自定义）
        flow-rules:
          nacos:
            server-addr: localhost:8848
            namespace: sentinel-rules   # Nacos 命名空间
            group-id: SENTINEL_GROUP
            data-id: ${spring.application.name}-flow-rules
            data-type: json
            rule-type: flow             # 规则类型
        # 熔断规则数据源
        degrade-rules:
          nacos:
            server-addr: localhost:8848
            namespace: sentinel-rules
            group-id: SENTINEL_GROUP
            data-id: ${spring.application.name}-degrade-rules
            data-type: json
            rule-type: degrade
```

**Nacos 中存储的规则格式（JSON）**：
```json
[
  {
    "resource": "queryOrder",
    "grade": 1,
    "count": 100,
    "strategy": 0,
    "controlBehavior": 0,
    "clusterMode": false
  }
]
```

**常见坑**：
- `data-type: json` 必须配置，否则 Sentinel 不知道如何解析。
- Nacos 中的规则 JSON 字段名要和 `FlowRule` 的字段名完全对应。
- 修改 Nacos 配置后，应用会自动更新规则，但 Dashboard 上显示的规则不会同步（Dashboard 读的是应用内存）。

**官方文档**：https://github.com/alibaba/Sentinel/wiki/动态规则扩展#nacos-数据源

---

### 知识点 4：集成 Apollo / Zookeeper 方案对比

**一句话概括**：原理相同，只是数据源实现不同，选哪个取决于公司已有的配置中心。

| 配置中心 | 依赖 artifact | 特点 |
|----------|---------------|------|
| Nacos | `sentinel-datasource-nacos` | 阿里系，与 Sentinel 同生态，推荐 |
| Apollo | `sentinel-datasource-apollo` | 携程开源，功能完善，有审计 |
| Zookeeper | `sentinel-datasource-zookeeper` | 老牌，但运维复杂 |
| Redis | `sentinel-datasource-redis` | 适合已有 Redis 的场景 |
| 文件 | `sentinel-datasource-extension` | 本地文件，适合开发测试 |

**官方文档**：https://github.com/alibaba/Sentinel/wiki/动态规则扩展#扩展数据源

---

### 知识点 5：Push 模式 vs Pull 模式

**一句话概括**：Push 模式实时性好但需要改造 Dashboard，Pull 模式简单但有延迟。

**Pull 模式**：
```
应用 ──定时轮询──→ 配置中心（每隔 N 秒拉一次）
优点：实现简单，不需要改 Dashboard
缺点：规则变更最多延迟 N 秒才生效
```

**Push 模式**：
```
Dashboard ──写入──→ 配置中心 ──推送──→ 应用（毫秒级生效）
优点：实时生效
缺点：需要改造 Dashboard 源码，让它写入配置中心而不是直接推应用
```

**Push 模式改造 Dashboard 的核心**：
修改 Dashboard 的 `FlowControllerV2`，将规则写入 Nacos 而不是直接调用应用的 API。

参考官方示例：https://github.com/alibaba/Sentinel/tree/master/sentinel-dashboard/src/main/java/com/alibaba/csp/sentinel/dashboard/rule/nacos

**官方文档**：https://github.com/alibaba/Sentinel/wiki/在生产环境中使用-Sentinel#push-模式

---

## Demo

见 `demos/demo_week7_1.yaml` — Nacos 动态数据源完整配置示例。

---

## 本单元小结

掌握了本单元内容，你应该能够：
- [ ] 解释规则持久化的必要性
- [ ] 说出 Push 模式和 Pull 模式的区别
- [ ] 配置 Nacos 数据源实现规则动态推送
- [ ] 知道 Nacos 中规则 JSON 的格式

## 完成打标
- [ ] Week 7 学习完成
- [ ] Demo 全部运行通过
- [ ] 小结自测通过
