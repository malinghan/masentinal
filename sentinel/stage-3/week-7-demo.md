# Week 7 Demo：规则持久化与动态数据源

## 一、演示目标

通过两个完整的 Demo，演示 Sentinel 规则持久化的核心能力：
1. 使用 Nacos 作为动态数据源
2. 规则变更实时推送到应用
3. 应用重启后规则自动恢复
4. Pull 模式 vs Push 模式对比

---

## 二、环境准备

### 2.1 启动 Nacos Server

**下载 Nacos**
```bash
# 下载 Nacos 2.x 版本
wget https://github.com/alibaba/nacos/releases/download/2.3.0/nacos-server-2.3.0.tar.gz
tar -xzf nacos-server-2.3.0.tar.gz
cd nacos/bin
```

**启动 Nacos（单机模式）**
```bash
# Linux/Mac
sh startup.sh -m standalone

# Windows
startup.cmd -m standalone
```

**访问 Nacos 控制台**
- 地址：http://localhost:8848/nacos
- 默认账号：nacos
- 默认密码：nacos

### 2.2 在 Nacos 中创建配置

**步骤：**
1. 登录 Nacos 控制台
2. 点击左侧菜单「配置管理」→「配置列表」
3. 点击右上角「+」创建配置

**配置信息：**
```
Data ID: sentinel-demo-flow-rules
Group:   SENTINEL_GROUP
配置格式: JSON
```

**配置内容：**
```json
[
  {
    "resource": "orderService",
    "grade": 1,
    "count": 5,
    "limitApp": "default",
    "strategy": 0,
    "controlBehavior": 0
  }
]
```

**字段说明：**
- `resource`: 资源名（对应代码中的 RESOURCE_NAME）
- `grade`: 限流阈值类型（0=线程数，1=QPS）
- `count`: 限流阈值（这里设置为 QPS=5）
- `limitApp`: 来源应用（default 表示所有来源）
- `strategy`: 流控模式（0=直接，1=关联，2=链路）
- `controlBehavior`: 流控效果（0=快速失败，1=Warm Up，2=排队等待）

### 2.3 Maven 依赖

已在 `pom.xml` 中添加：
```xml
<!-- Nacos 数据源 -->
<dependency>
    <groupId>com.alibaba.csp</groupId>
    <artifactId>sentinel-datasource-nacos</artifactId>
    <version>1.8.8</version>
</dependency>

<!-- JSON 解析 -->
<dependency>
    <groupId>com.alibaba.fastjson2</groupId>
    <artifactId>fastjson2</artifactId>
    <version>2.0.43</version>
</dependency>
```

---

## 三、Demo 1：基础演示

### 3.1 代码位置
`src/main/java/com/malinghan/masentinal/stage2/demos/DemoWeek7.java`

### 3.2 核心功能

**1. 初始化 Nacos 数据源**
```java
ReadableDataSource<String, List<FlowRule>> dataSource = new NacosDataSource<>(
    NACOS_SERVER_ADDR,  // Nacos 地址
    GROUP_ID,           // 分组
    DATA_ID,            // 配置 ID
    source -> JSON.parseObject(source, new TypeReference<List<FlowRule>>() {})
);

// 注册到 FlowRuleManager
FlowRuleManager.register2Property(dataSource.getProperty());
```

**2. 监听规则变更**
```java
dataSource.getProperty().addListener(newRules -> {
    System.out.println(">>> 检测到规则变更！");
    // 打印新规则
});
```

### 3.3 运行步骤

**步骤1：启动 Demo**
```bash
cd /Users/malinghan/project/masentinal
mvn clean compile
mvn exec:java -Dexec.mainClass="com.malinghan.masentinal.stage3.demos.DemoWeek7"
```

**预期输出：**
```
=== Week 7: 规则持久化与动态数据源 ===

【演示1】初始化 Nacos 数据源
✓ Nacos 数据源初始化成功
  - Nacos 地址: localhost:8848
  - Data ID: sentinel-demo-flow-rules
  - Group: SENTINEL_GROUP

【演示2】查看当前加载的规则
当前生效的规则数量: 1
  - 资源: orderService
    阈值类型: QPS
    阈值: 5.0
    流控模式: 直接
    流控效果: 快速失败

【演示3】等待 Nacos 规则变更...
请在 Nacos 控制台修改规则，观察应用自动更新
```

**步骤2：修改 Nacos 配置**
1. 打开 Nacos 控制台
2. 找到 `sentinel-demo-flow-rules` 配置
3. 点击「编辑」
4. 将 `count` 从 `5` 改为 `10`
5. 点击「发布」

**预期输出（应用自动打印）：**
```
>>> 检测到规则变更！
>>> 新规则数量: 1
  - 资源: orderService, QPS阈值: 10.0
```

**关键点：**
- ✓ 应用无需重启
- ✓ 规则变更毫秒级生效
- ✓ 这就是 Push 模式的威力

---

## 四、Demo 2：完整演示

### 4.1 代码位置
`src/main/java/com/malinghan/masentinal/stage2/demos/DemoWeek7Complete.java`

### 4.2 演示流程

这个 Demo 模拟了完整的业务场景：
1. 从 Nacos 加载初始规则
2. 模拟业务请求，触发限流
3. 动态修改规则
4. 观察新规则立即生效

### 4.3 运行步骤

**步骤1：确保 Nacos 配置正确**
- Data ID: `sentinel-demo-flow-rules`
- Group: `SENTINEL_GROUP`
- 配置内容：`count: 5`（QPS=5）

**步骤2：启动 Demo**
```bash
mvn exec:java -Dexec.mainClass="com.malinghan.masentinal.stage3.demos.DemoWeek7Complete"
```

**步骤3：观察输出**

**阶段1：加载初始规则**
```
=== Week 7: 完整的规则持久化演示 ===

【步骤1】初始化 Nacos 数据源
✓ Nacos 数据源初始化成功
  监听配置: sentinel-demo-flow-rules @ SENTINEL_GROUP

【步骤2】查看从 Nacos 加载的初始规则
当前生效规则：
  资源: orderService, QPS阈值: 5.0, 模式: 直接, 效果: 快速失败
```

**阶段2：模拟请求（初始规则 QPS=5）**
```
【步骤3】模拟业务请求（当前规则：QPS=5）

开始发送 10 个请求...
  [1] ✓ 请求通过
  [2] ✓ 请求通过
  [3] ✓ 请求通过
  [4] ✓ 请求通过
  [5] ✓ 请求通过
  [6] ✗ 请求被限流
  [7] ✗ 请求被限流
  [8] ✗ 请求被限流
  [9] ✗ 请求被限流
  [10] ✗ 请求被限流

初始规则 - 统计结果：
  通过: 5 个
  限流: 5 个
  通过率: 50.0%
```

**阶段3：等待修改规则**
```
【步骤4】请在 Nacos 控制台修改规则
修改建议：将 count 从 5 改为 10
Nacos 控制台: http://localhost:8848/nacos
Data ID: sentinel-demo-flow-rules
Group: SENTINEL_GROUP

等待 30 秒，请在此期间修改规则...
倒计时: 30 秒
```

**此时操作：**
1. 打开 Nacos 控制台
2. 编辑 `sentinel-demo-flow-rules`
3. 将 `count` 改为 `10`
4. 发布配置

**应用自动打印：**
```
>>> [规则变更通知] 检测到 Nacos 配置更新！
    新规则 - 资源: orderService, QPS: 10.0
```

**阶段4：再次测试（新规则 QPS=10）**
```
【步骤5】再次模拟业务请求（观察新规则是否生效）
当前生效规则：
  资源: orderService, QPS阈值: 10.0, 模式: 直接, 效果: 快速失败

开始发送 15 个请求...
  [1] ✓ 请求通过
  [2] ✓ 请求通过
  [3] ✓ 请求通过
  [4] ✓ 请求通过
  [5] ✓ 请求通过
  [6] ✓ 请求通过
  [7] ✓ 请求通过
  [8] ✓ 请求通过
  [9] ✓ 请求通过
  [10] ✓ 请求通过
  [11] ✗ 请求被限流
  [12] ✗ 请求被限流
  [13] ✗ 请求被限流
  [14] ✗ 请求被限流
  [15] ✗ 请求被限流

修改后规则 - 统计结果：
  通过: 10 个
  限流: 5 个
  通过率: 66.7%
```

**总结：**
```
=== 演示完成 ===

总结：
✓ 规则从 Nacos 加载成功
✓ 规则变更实时生效（无需重启应用）
✓ 应用重启后规则自动恢复
```

---

## 五、核心原理解析

### 5.1 数据流向（Push 模式）

```
┌─────────────┐
│   运维人员   │
└──────┬──────┘
       │ 1. 修改规则
       ↓
┌─────────────┐
│    Nacos    │
│ 配置中心     │
└──────┬──────┘
       │ 2. 推送变更通知
       ↓
┌─────────────┐
│  应用节点    │
│ NacosData   │
│   Source    │
└──────┬──────┘
       │ 3. 拉取新规则
       ↓
┌─────────────┐
│ FlowRule    │
│  Manager    │
└──────┬──────┘
       │ 4. 更新内存规则
       ↓
┌─────────────┐
│  新规则生效  │
└─────────────┘
```

### 5.2 NacosDataSource 工作原理

**初始化阶段：**
```java
NacosDataSource dataSource = new NacosDataSource<>(
    serverAddr,  // 连接 Nacos
    groupId,
    dataId,
    parser       // JSON 解析器
);

// 1. 首次加载规则
List<FlowRule> rules = dataSource.loadConfig();

// 2. 注册监听器（监听 Nacos 配置变更）
dataSource.getProperty().addListener(newRules -> {
    FlowRuleManager.loadRules(newRules);  // 更新内存规则
});
```

**运行时阶段：**
```
Nacos 配置变更
    ↓
Nacos 推送通知（长轮询机制）
    ↓
NacosDataSource 收到通知
    ↓
调用 parser 解析 JSON
    ↓
触发 Listener
    ↓
FlowRuleManager.loadRules()
    ↓
新规则生效（毫秒级）
```

### 5.3 Pull 模式 vs Push 模式

**Pull 模式（定时拉取）**
```java
// 应用每隔 N 秒主动拉取一次
ScheduledExecutorService executor = Executors.newScheduledThreadPool(1);
executor.scheduleAtFixedRate(() -> {
    List<FlowRule> rules = loadFromNacos();
    FlowRuleManager.loadRules(rules);
}, 0, 10, TimeUnit.SECONDS);  // 每 10 秒拉取一次

// 缺点：规则变更最多延迟 10 秒
```

**Push 模式（实时推送）**
```java
// Nacos 主动推送变更通知
NacosDataSource dataSource = new NacosDataSource<>(...);
dataSource.getProperty().addListener(newRules -> {
    FlowRuleManager.loadRules(newRules);  // 立即生效
});

// 优点：毫秒级生效
```

---

## 六、生产环境配置

### 6.1 Spring Boot 集成方式

**application.yml**
```yaml
spring:
  application:
    name: order-service
  cloud:
    sentinel:
      transport:
        dashboard: localhost:8080
      datasource:
        # 流控规则
        flow:
          nacos:
            server-addr: localhost:8848
            namespace: sentinel-prod
            group-id: SENTINEL_GROUP
            data-id: ${spring.application.name}-flow-rules
            data-type: json
            rule-type: flow
        # 熔断规则
        degrade:
          nacos:
            server-addr: localhost:8848
            namespace: sentinel-prod
            group-id: SENTINEL_GROUP
            data-id: ${spring.application.name}-degrade-rules
            data-type: json
            rule-type: degrade
        # 热点参数规则
        param-flow:
          nacos:
            server-addr: localhost:8848
            namespace: sentinel-prod
            group-id: SENTINEL_GROUP
            data-id: ${spring.application.name}-param-flow-rules
            data-type: json
            rule-type: param-flow
        # 系统规则
        system:
          nacos:
            server-addr: localhost:8848
            namespace: sentinel-prod
            group-id: SENTINEL_GROUP
            data-id: ${spring.application.name}-system-rules
            data-type: json
            rule-type: system
        # 授权规则
        authority:
          nacos:
            server-addr: localhost:8848
            namespace: sentinel-prod
            group-id: SENTINEL_GROUP
            data-id: ${spring.application.name}-authority-rules
            data-type: json
            rule-type: authority
```

### 6.2 Nacos 配置规范

**命名规范：**
```
Data ID: {应用名}-{规则类型}-rules
Group:   SENTINEL_GROUP
命名空间: sentinel-prod（生产环境）
```

**示例：**
```
order-service-flow-rules        # 订单服务流控规则
order-service-degrade-rules     # 订单服务熔断规则
payment-service-flow-rules      # 支付服务流控规则
```

### 6.3 规则配置示例

**流控规则（flow-rules）**
```json
[
  {
    "resource": "/api/order/create",
    "grade": 1,
    "count": 100,
    "limitApp": "default",
    "strategy": 0,
    "controlBehavior": 0
  },
  {
    "resource": "/api/order/query",
    "grade": 1,
    "count": 500,
    "limitApp": "default",
    "strategy": 0,
    "controlBehavior": 2,
    "maxQueueingTimeMs": 2000
  }
]
```

**熔断规则（degrade-rules）**
```json
[
  {
    "resource": "paymentService",
    "grade": 0,
    "count": 500,
    "timeWindow": 10,
    "minRequestAmount": 5,
    "slowRatioThreshold": 0.5
  }
]
```

---

## 七、常见问题

### 7.1 规则不生效

**问题：修改 Nacos 配置后，应用没有更新规则**

**排查步骤：**
1. 检查 Nacos 连接是否正常
   ```bash
   curl http://localhost:8848/nacos/v1/cs/configs?dataId=sentinel-demo-flow-rules&group=SENTINEL_GROUP
   ```

2. 检查应用日志是否有异常
   ```
   查找关键字：NacosDataSource、loadConfig、parseException
   ```

3. 检查 JSON 格式是否正确
   ```bash
   # 使用 JSON 校验工具
   cat rules.json | jq .
   ```

4. 检查字段名是否匹配
   ```
   Nacos 中的字段名必须和 FlowRule 类的字段名一致
   例如：resource、grade、count、limitApp 等
   ```

### 7.2 应用启动时找不到 Nacos 配置

**问题：应用启动报错 `ConfigNotFoundException`**

**解决方案：**
1. 先在 Nacos 中创建配置
2. 再启动应用

或者配置容错：
```yaml
spring:
  cloud:
    sentinel:
      datasource:
        flow:
          nacos:
            server-addr: localhost:8848
            data-id: xxx
            # 配置不存在时不报错
            fail-fast: false
```

### 7.3 规则格式错误

**问题：Nacos 中配置了规则，但应用解析失败**

**常见错误：**
```json
// ✗ 错误：字段名拼写错误
{
  "resourceName": "xxx",  // 应该是 resource
  "qps": 100              // 应该是 count
}

// ✓ 正确
{
  "resource": "xxx",
  "grade": 1,
  "count": 100
}
```

---

## 八、进阶：改造 Dashboard 支持 Push 模式

### 8.1 为什么需要改造

**默认情况：**
```
Dashboard → 直接调用应用 API → 更新内存规则
问题：规则只在内存，重启丢失
```

**改造后：**
```
Dashboard → 写入 Nacos → 推送到应用 → 更新内存规则
优点：规则持久化，重启自动恢复
```

### 8.2 改造步骤（简要）

1. 修改 Dashboard 源码
2. 实现 `DynamicRuleProvider` 和 `DynamicRulePublisher`
3. 将规则写入 Nacos 而不是直接推应用

**参考官方示例：**
https://github.com/alibaba/Sentinel/tree/master/sentinel-dashboard/src/test/java/com/alibaba/csp/sentinel/dashboard/rule/nacos

---

## 九、总结

### 9.1 核心要点

✓ **规则持久化是生产必备**
- 默认规则存内存，重启丢失
- 使用 Nacos 等配置中心持久化

✓ **Push 模式优于 Pull 模式**
- Push 模式：实时生效（毫秒级）
- Pull 模式：有延迟（秒级）

✓ **配置规范很重要**
- 统一命名规范
- JSON 格式严格校验
- 字段名必须匹配

### 9.2 学习检查清单

- [ ] 理解为什么需要规则持久化
- [ ] 掌握 NacosDataSource 的使用
- [ ] 能够配置 Spring Boot 集成 Nacos
- [ ] 理解 Push 模式和 Pull 模式的区别
- [ ] 知道如何排查规则不生效的问题
- [ ] 了解 Dashboard 改造的必要性

### 9.3 下一步

- Week 8：集群限流（分布式场景下的限流方案）
- Week 9：源码分析与生产实践

---

## 参考资料

- [Sentinel 动态规则扩展](https://github.com/alibaba/Sentinel/wiki/动态规则扩展)
- [Sentinel 生产环境使用](https://github.com/alibaba/Sentinel/wiki/在生产环境中使用-Sentinel)
- [Nacos 数据源配置](https://ruyueshuke.com/blog/sentinel/posts/27-rule-persistence/)
- [Sentinel Dashboard Nacos 改造](https://github.com/eacdy/Sentinel-Dashboard-Nacos)
