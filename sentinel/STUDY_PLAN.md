# Alibaba Sentinel 学习大纲

## 技术背景与用途

Sentinel 是阿里巴巴开源的面向分布式服务架构的流量控制组件，核心解决微服务场景下的**流量控制、熔断降级、系统自适应保护**问题。它从阿里双十一大促场景中沉淀而来，能在高并发下保护服务不被打垮。相比 Hystrix，Sentinel 提供了更丰富的流控策略和实时监控 Dashboard，是 Spring Cloud Alibaba 生态的核心组件之一。

---

## 阶段路径图

```
[ 阶段一：入门 ]        →      [ 阶段二：进阶 ]        →      [ 阶段三：高级 ]
  Week 1 - Week 3               Week 4 - Week 6               Week 7 - Week 9

  核心概念与基础使用          流控规则深入与熔断            集群限流与生产实践
  资源定义与规则配置          热点参数与系统保护            持久化与动态规则
  Dashboard 监控             注解与 Spring 集成            源码分析与扩展
```

---

## 阶段一：入门（Week 1 - Week 3）

### Week 1：Sentinel 核心概念与快速上手
- Sentinel 是什么，解决什么问题
- 核心概念：资源（Resource）、规则（Rule）、Slot Chain
- 与 Hystrix 的对比
- 引入依赖，第一个限流 Demo
- Sentinel Dashboard 安装与启动

### Week 2：流量控制规则基础
- 流控规则的五个核心字段
- 三种流控模式：直接、关联、链路
- 两种流控效果：快速失败、Warm Up（预热）
- 排队等待（匀速通过）效果
- 编程方式配置规则 vs Dashboard 配置

### Week 3：熔断降级基础
- 熔断降级的意义与三种策略
- 慢调用比例熔断
- 异常比例 / 异常数熔断
- 熔断状态机：CLOSED → OPEN → HALF_OPEN
- BlockException 处理与 Fallback 编写

---

## 阶段二：进阶（Week 4 - Week 6）

### Week 4：热点参数限流
- 热点参数限流的使用场景
- @SentinelResource 注解详解
- 参数索引与参数例外项配置
- 热点规则的编程配置方式
- 常见坑：参数类型匹配问题

### Week 5：系统自适应保护与授权规则
- 系统保护规则：Load、CPU、RT、QPS、线程数
- 自适应保护的原理（BBR 算法思想）
- 授权规则：黑白名单流控
- RequestOriginParser 自定义来源解析
- 多维度规则组合使用

### Week 6：Spring Cloud Alibaba 集成
- spring-cloud-starter-alibaba-sentinel 集成
- Feign + Sentinel 熔断配置
- RestTemplate + Sentinel
- Web 请求自动埋点原理
- 统一异常处理与自定义 BlockExceptionHandler

---

## 阶段三：高级（Week 7 - Week 9）

### Week 7：规则持久化与动态数据源
- 为什么需要规则持久化（重启丢失问题）
- DataSource 扩展接口设计
- 集成 Nacos 实现动态规则推送
- 集成 Apollo / Zookeeper 方案对比
- Push 模式 vs Pull 模式

### Week 8：集群限流
- 集群限流的应用场景
- Token Server 与 Token Client 架构
- 嵌入模式 vs 独立模式
- 集群限流规则配置
- 集群限流的降级策略（Token Server 不可用时）

### Week 9：源码分析与生产实践
- Slot Chain 责任链源码走读
- StatisticSlot 滑动窗口统计原理
- FlowSlot 流控判断逻辑
- 生产环境最佳实践与常见问题排查
- 自定义 Slot 扩展 Sentinel 能力

---

## 学习路径总览

| 阶段 | Week | 主题 | 完成 |
|------|------|------|------|
| 阶段一：入门 | Week 1 | 核心概念与快速上手 | [ ] |
| 阶段一：入门 | Week 2 | 流量控制规则基础 | [ ] |
| 阶段一：入门 | Week 3 | 熔断降级基础 | [ ] |
| 阶段二：进阶 | Week 4 | 热点参数限流 | [ ] |
| 阶段二：进阶 | Week 5 | 系统自适应保护与授权规则 | [ ] |
| 阶段二：进阶 | Week 6 | Spring Cloud Alibaba 集成 | [ ] |
| 阶段三：高级 | Week 7 | 规则持久化与动态数据源 | [ ] |
| 阶段三：高级 | Week 8 | 集群限流 | [ ] |
| 阶段三：高级 | Week 9 | 源码分析与生产实践 | [ ] |

---

## 学习资源

### 官方文档
- 官方 Wiki：https://github.com/alibaba/Sentinel/wiki
- 中文介绍：https://github.com/alibaba/Sentinel/wiki/介绍
- 快速开始：https://github.com/alibaba/Sentinel/wiki/快速开始

### 官方教程 / 指南
- Spring Cloud Alibaba 集成文档：https://spring-cloud-alibaba-group.github.io/github-pages/hoxton/en-us/index.html#_spring_cloud_alibaba_sentinel
- Sentinel Dashboard 使用指南：https://github.com/alibaba/Sentinel/wiki/控制台

### 优秀博客 / 社区
- Sentinel GitHub Issues（常见问题）：https://github.com/alibaba/Sentinel/issues
- 阿里云开发者社区 Sentinel 专栏：https://developer.aliyun.com/article/tag/sentinel
- 掘金 Sentinel 系列文章搜索：https://juejin.cn/search?query=sentinel

### 视频资源
- 尚硅谷 SpringCloud Alibaba 教程（含 Sentinel 章节）：https://www.bilibili.com/video/BV18E411x7eT
- 黑马程序员微服务教程（含 Sentinel）：https://www.bilibili.com/video/BV1LQ4y127n4
