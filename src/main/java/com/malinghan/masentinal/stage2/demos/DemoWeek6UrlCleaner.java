package com.malinghan.masentinal.stage2.demos;

import com.alibaba.csp.sentinel.adapter.web.common.UrlCleaner;
import org.springframework.stereotype.Component;

/**
 * Week 6 Demo 2: URL 清洗器
 *
 * 作用：将路径参数合并，避免每个 ID 都成为独立的 Sentinel 资源。
 *
 * 问题场景（不配置 UrlCleaner）：
 *   /api/product/1   → 资源1
 *   /api/product/2   → 资源2
 *   /api/product/3   → 资源3
 *   ... 资源数量爆炸，规则无法复用
 *
 * 配置后：
 *   /api/product/1   → /api/product/{id}
 *   /api/product/2   → /api/product/{id}  （同一个资源）
 *   /api/product/3   → /api/product/{id}  （同一个资源）
 *
 * 注册方式：声明为 Spring Bean（@Component），Sentinel 自动发现并使用。
 */
@Component
public class DemoWeek6UrlCleaner implements UrlCleaner {

    @Override
    public String clean(String originUrl) {
        if (originUrl == null) {
            return null;
        }
        // 将纯数字路径段替换为 {id}
        // /api/product/123        → /api/product/{id}
        // /api/order/456/items    → /api/order/{id}/items
        // /api/user/789/orders/1  → /api/user/{id}/orders/{id}
        return originUrl.replaceAll("/\\d+", "/{id}");
    }
}
