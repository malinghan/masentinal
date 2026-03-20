# Sentinel 学习教程全局进度

## 文档状态说明

| 状态 | 含义 |
|------|------|
| ✅ 已完成 | 文档已生成，内容完整 |
| 📝 已补充 | 在原有文档基础上新增了深入讲解 |
| ⬜ 待完成 | 尚未生成文档 |

---

## 阶段一：入门（Stage 1）

| 文件 | 状态 | 内容 |
|------|------|------|
| `stage-1/week-1.md` | ✅ 已完成 | Sentinel 核心概念、Resource/Rule/Slot Chain、Dashboard 安装 |
| `stage-1/week-2.md` | ✅ 已完成 | FlowRule 五字段、三种流控模式、三种流控效果 |
| `stage-1/warmup-deep-dive.md` | 📝 已补充 | Warm Up 预热机制深入讲解、流程图、伪代码、适用场景、常见误区 |
| `stage-1/week-3.md` | ✅ 已完成 | 熔断降级三种策略、熔断状态机、DegradeRule 配置、Fallback 编写 |
| `stage-1/demos/demo_week1_1.java` | ✅ 已完成 | 第一个限流 Demo |
| `stage-1/demos/demo_week2_1.java` | ✅ 已完成 | 三种流控效果演示 |
| `stage-1/demos/demo_week3_1.java` | ✅ 已完成 | 慢调用比例熔断演示 |

---

## 阶段二：进阶（Stage 2）

| 文件 | 状态 | 内容 |
|------|------|------|
| `stage-2/week-4.md` | ✅ 已完成 | 热点参数限流、@SentinelResource 注解、参数例外项 |
| `stage-2/week-5.md` | ✅ 已完成 | 系统自适应保护（BBR）、授权规则、RequestOriginParser |
| `stage-2/week-6.md` | ✅ 已完成 | Spring Cloud Alibaba 集成、Feign 熔断、UrlCleaner、统一异常处理 |
| `stage-2/demos/demo_week4_1.java` | ✅ 已完成 | 热点参数限流演示 |
| `stage-2/demos/demo_week5_1.java` | ✅ 已完成 | 授权规则演示 |
| `stage-2/demos/demo_week6_1.yaml` | ✅ 已完成 | Spring Boot 配置示例 |
| `stage-2/demos/demo_week6_2.java` | ✅ 已完成 | 统一异常处理 + UrlCleaner 组件 |

---

## 阶段三：高级（Stage 3）

| 文件 | 状态 | 内容 |
|------|------|------|
| `stage-3/week-7.md` | ✅ 已完成 | 规则持久化、DataSource 接口、Nacos 集成、Push vs Pull 模式 |
| `stage-3/week-8.md` | ✅ 已完成 | 集群限流、Token Server/Client 架构、嵌入模式 vs 独立模式 |
| `stage-3/week-9.md` | ✅ 已完成 | Slot Chain 源码、滑动窗口原理、生产实践、自定义 Slot |
| `stage-3/demos/demo_week7_1.yaml` | ✅ 已完成 | Nacos 动态数据源完整配置 |
| `stage-3/demos/demo_week8_1.java` | ✅ 已完成 | 集群限流配置演示 |
| `stage-3/demos/demo_week9_1.java` | ✅ 已完成 | 自定义 Slot 演示 |

---

## 待补充内容

以下内容在现有三个 Stage 中未覆盖，按重要程度排列：

| 主题 | 重要程度 | 建议位置 | 说明 |
|------|----------|----------|------|
| Gateway 网关限流 | ★★★ | stage-2 补充 | Spring Cloud Gateway + Sentinel 集成，API 维度限流，生产常用 |
| Dubbo 适配 | ★★★ | stage-2 补充 | Dubbo RPC 场景的 Sentinel 集成方式，与 Feign 不同 |
| Dashboard 源码改造（Push 模式实操） | ★★ | stage-3 补充 | Week 7 提到了原理，但缺少完整的改造步骤和代码 |
| @SentinelResource 完整用法 | ★★ | stage-1 补充 | blockHandlerClass 跨类配置、exceptionsToIgnore 等完整参数 |
| Feign 超时与熔断联动 | ★★ | stage-2 补充 | 熔断 timeWindow 和 Feign connectTimeout/readTimeout 的配合关系 |
| 多环境规则隔离 | ★★ | stage-3 补充 | 开发/测试/生产环境规则如何通过 Nacos namespace 隔离管理 |
| 压测与阈值评估方法 | ★ | stage-3 补充 | 如何通过压测得出合理的限流阈值，结合 Sentinel 监控数据分析 |

---

## 学习路径总览

```
[ 阶段一：入门 ]      →    [ 阶段二：进阶 ]      →    [ 阶段三：高级 ]
  Week 1-3                  Week 4-6                  Week 7-9

  核心概念 ✅               热点参数限流 ✅            规则持久化 ✅
  流控规则 ✅               系统保护 ✅                集群限流 ✅
  Warm Up 深入 📝           授权规则 ✅                源码分析 ✅
  熔断降级 ✅               Spring Cloud 集成 ✅
                            ⬜ Gateway 限流
                            ⬜ Dubbo 适配
```

---

## 快速导航

- 大纲总览：`README.md`
- Warm Up 深入讲解：`stage-1/warmup-deep-dive.md`
- Spring Boot 配置参考：`stage-2/demos/demo_week6_1.yaml`
- Nacos 数据源配置参考：`stage-3/demos/demo_week7_1.yaml`
