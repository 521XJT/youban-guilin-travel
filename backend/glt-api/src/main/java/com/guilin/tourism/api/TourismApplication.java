package com.guilin.tourism.api;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 桂林智慧旅游服务平台 · 后端启动类。
 *
 * <p>模块结构：glt-common（通用）→ glt-algorithm（遗传算法引擎）→ glt-domain（数据访问）
 * → glt-service（业务服务）→ glt-api（REST 接口）。</p>
 */
@SpringBootApplication(scanBasePackages = "com.guilin.tourism")
@MapperScan("com.guilin.tourism.domain.mapper")
public class TourismApplication {

    public static void main(String[] args) {
        SpringApplication.run(TourismApplication.class, args);
    }
}
