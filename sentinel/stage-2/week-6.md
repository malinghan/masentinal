# Week 6：Spring Cloud Alibaba 集成

> 所属阶段：阶段二 · 进阶（本阶段共 3 个单元，这是第 3 个）

## 学习目标

完成本单元后你应该能：
- 在 Spring Boot 项目中集成 Sentinel
- 配置 Feign + Sentinel 熔断
- 理解 Web 请求自动埋点原理
- 实现统一的限流/熔断异常处理

---

## 知识点列表

- [ ] spring-cloud-starter-alibaba-sentinel 集成
- [ ] Feign + Sentinel 熔断配置
- [ ] RestTemplate + Sentinel
- [ ] Web 请求自动埋点原理
- [ ] 统一异常处理与自定义 BlockExceptionHandler

---

## 知识点讲解

### 知识点 1：Spring Cloud Alibaba Sentinel 集成

**一句话概括**：引入 starter 依赖后，大部分配置通过 `application.yml` 完成，零代码接入。

**Maven 依赖**：
```xml
<dependency>
    <groupId>com.alibaba.cloud</groupId>
    <artifactId>spring-cloud-starter-alibaba-sentinel</artifactId>
</dependency>
```

**application.yml 核心配置**：
```yaml
spring:
  cloud:
    sentinel:
      transport:
        dashboard: localhost:8080   # Dashboard 地址
        port: 8719                  # 应用与 Dashboard 通信端口
      eager: true                   # 应用启动时主动连接 Dashboard（默认懒加载）
      web-context-unify: false      # 关闭 Web 上下文统一，支持链路模式
```

**自动配置内容**：
- 自动注册 `SentinelWebInterceptor`，对所有 HTTP 请求自动埋点
- 自动注册 `SentinelFeign`，对 Feign 调用自动埋点
- 自动注册 `SentinelBeanPostProcessor`，处理 `@SentinelResource` 注解

**官方文档**：https://github.com/alibaba/spring-cloud-alibaba/wiki/Sentinel

---

### 知识点 2：Feign + Sentinel 熔断配置

**一句话概括**：开启 `feign.sentinel.enabled=true` 后，Feign 接口的每个方法自动成为 Sentinel 资源。

**配置步骤**：

1. 开启 Feign Sentinel 支持：
```yaml
feign:
  sentinel:
    enabled: true
```

2. 定义 Feign 接口：
```java
@FeignClient(name = "product-service", fallback = ProductFeignFallback.class)
public interface ProductFeignClient {
    @GetMapping("/product/{id}")
    Product getProduct(@PathVariable Long id);
}
```

3. 实现 Fallback 类：
```java
@Component
public class ProductFeignFallback implements ProductFeignClient {
    @Override
    public Product getProduct(Long id) {
        // 熔断时返回默认值
        return Product.empty("服务暂不可用");
    }
}
```

4. 如果需要知道具体的异常原因，用 `FallbackFactory`：
```java
@Component
public class ProductFeignFallbackFactory implements FallbackFactory<ProductFeignClient> {
    @Override
    public ProductFeignClient create(Throwable cause) {
        return id -> {
            log.error("调用 product-service 失败", cause);
            if (cause instanceof FlowException) {
                return Product.empty("服务限流");
            }
            return Product.empty("服务异常");
        };
    }
}

// Feign 接口改为使用 fallbackFactory
@FeignClient(name = "product-service", fallbackFactory = ProductFeignFallbackFactory.class)
public interface ProductFeignClient { ... }
```

**常见坑**：
- `fallback` 和 `fallbackFactory` 只能选一个，不能同时配置。
- Feign 的 Fallback 只在 Sentinel 触发 `BlockException` 或调用抛出异常时生效，不是所有异常都走 Fallback。

**官方文档**：https://github.com/alibaba/spring-cloud-alibaba/wiki/Sentinel#feign-支持

---

### 知识点 3：RestTemplate + Sentinel

**一句话概括**：在 RestTemplate Bean 上加 `@SentinelRestTemplate` 注解即可开启保护。

```java
@Bean
@SentinelRestTemplate(
    blockHandler = "handleBlock",
    blockHandlerClass = SentinelBlockHandler.class,
    fallback = "handleFallback",
    fallbackClass = SentinelBlockHandler.class
)
public RestTemplate restTemplate() {
    return new RestTemplate();
}

// 处理类（静态方法）
public class SentinelBlockHandler {
    public static ClientHttpResponse handleBlock(
            HttpRequest request, byte[] body,
            ClientHttpRequestExecution execution,
            BlockException ex) {
        // 返回降级响应
        return new SentinelClientHttpResponse("{\"code\":429,\"msg\":\"服务限流\"}");
    }

    public static ClientHttpResponse handleFallback(
            HttpRequest request, byte[] body,
            ClientHttpRequestExecution execution,
            BlockException ex) {
        return new SentinelClientHttpResponse("{\"code\":500,\"msg\":\"服务异常\"}");
    }
}
```

**官方文档**：https://github.com/alibaba/spring-cloud-alibaba/wiki/Sentinel#resttemplate-支持

---

### 知识点 4：Web 请求自动埋点原理

**一句话概括**：`SentinelWebInterceptor` 拦截所有 HTTP 请求，自动以 URL 为资源名进行埋点。

**自动埋点流程**：
```
HTTP 请求
    ↓
SentinelWebInterceptor.preHandle()
    ↓
ContextUtil.enter(contextName, origin)  // 建立调用上下文
    ↓
SphU.entry(url, EntryType.IN)           // 以 URL 为资源名
    ↓
执行 Controller 方法
    ↓
SentinelWebInterceptor.afterCompletion()
    ↓
entry.exit()                            // 释放资源
```

**资源名规则**：
- 默认以请求 URL 作为资源名，如 `/api/product/1`
- 可以通过 `UrlCleaner` 自定义资源名（合并路径参数）：

```java
@Component
public class MyUrlCleaner implements UrlCleaner {
    @Override
    public String clean(String originUrl) {
        // 将 /api/product/123 → /api/product/{id}
        // 避免每个 ID 都成为独立资源
        return originUrl.replaceAll("/\\d+", "/{id}");
    }
}
```

**常见坑**：
- 不配置 `UrlCleaner` 时，`/api/product/1`、`/api/product/2` 是两个不同资源，规则无法复用。
- 生产环境必须配置 `UrlCleaner`，否则资源数量会爆炸。

**官方文档**：https://github.com/alibaba/Sentinel/wiki/主流框架的适配#web-适配

---

### 知识点 5：统一异常处理与自定义 BlockExceptionHandler

**一句话概括**：实现 `BlockExceptionHandler` 接口，统一处理所有 Sentinel 拦截的请求，返回标准 JSON 响应。

```java
@Component
public class GlobalBlockExceptionHandler implements BlockExceptionHandler {

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       BlockException e) throws Exception {
        response.setContentType("application/json;charset=UTF-8");
        response.setStatus(429);

        String msg;
        if (e instanceof FlowException) {
            msg = "请求过于频繁，请稍后重试";
        } else if (e instanceof DegradeException) {
            msg = "服务暂时不可用，请稍后重试";
        } else if (e instanceof ParamFlowException) {
            msg = "热点参数限流";
        } else if (e instanceof SystemBlockException) {
            msg = "系统繁忙，请稍后重试";
        } else if (e instanceof AuthorityException) {
            msg = "无访问权限";
        } else {
            msg = "服务限流";
        }

        response.getWriter().write(
            "{\"code\":429,\"message\":\"" + msg + "\"}"
        );
    }
}
```

**官方文档**：https://github.com/alibaba/Sentinel/wiki/主流框架的适配#web-适配

---

## Demo

见 `demos/demo_week6_1.yaml` 和 `demos/demo_week6_2.java` — Spring Boot 集成配置示例和统一异常处理。

---

## 本单元小结

掌握了本单元内容，你应该能够：
- [ ] 在 Spring Boot 项目中完成 Sentinel 零代码接入
- [ ] 配置 Feign + Sentinel 熔断并实现 FallbackFactory
- [ ] 实现 UrlCleaner 合并路径参数资源名
- [ ] 实现统一的 BlockExceptionHandler 返回标准 JSON

## 完成打标
- [ ] Week 6 学习完成
- [ ] Demo 全部运行通过
- [ ] 小结自测通过
