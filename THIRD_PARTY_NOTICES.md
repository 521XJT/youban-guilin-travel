# 第三方组件与许可声明

本仓库中的项目自有源码、数据库结构/合成演示数据、文档与示例配置采用根目录 [LICENSE](LICENSE) 所载的 MIT 许可证，版权人为 Xiaoxie（2026）。

下列第三方组件仅通过 Maven（后端）和 npm（管理端）的依赖声明与锁文件按需下载；本仓库不附带、不再分发其 JAR、node_modules、二进制文件或源码。各组件仍受其各自许可证约束，如与本仓库 MIT 许可证有不同之处，以第三方组件自身许可证为准。构建/分发时请遵守相应许可（尤其注意含 GPL/EPL/LGPL/MPL 或双许可组件），并保留上游 NOTICE 与许可文本。本文件不构成法律意见。

## 后端（Maven）主要第三方组件

| 组件 | 版本（本次构建观察） | 许可证 | 上游参考 |
| --- | --- | --- | --- |
| Spring Boot | 3.2.5 | Apache-2.0 | https://spring.io/projects/spring-boot |
| Spring Framework | 6.1.6 | Apache-2.0 | https://spring.io/projects/spring-framework |
| Spring Security | 6.2.4 | Apache-2.0 | https://spring.io/projects/spring-security |
| Apache Tomcat（嵌入式） | 10.1.20 | Apache-2.0 | https://tomcat.apache.org/ |
| HikariCP | 5.0.1 | Apache-2.0 | https://github.com/brettwooldridge/HikariCP |
| Jackson | 2.15.4 | Apache-2.0 | https://github.com/FasterXML/jackson |
| MyBatis-Plus | 3.5.5 | Apache-2.0 | https://github.com/baomidou/mybatis-plus |
| MyBatis | 3.5.15 | Apache-2.0 | https://github.com/mybatis/mybatis-3 |
| MyBatis-Spring | 3.0.3 | Apache-2.0 | https://github.com/mybatis/spring |
| JSqlParser | 4.6 | LGPL-2.1 或 Apache-2.0（双许可） | https://github.com/JSQLParser/JSqlParser |
| H2 Database | 2.2.224 | MPL-2.0 或 EPL-1.0（双许可） | https://www.h2database.com/ |
| MySQL Connector/J | 8.3.0 | GPL-2.0 with Universal FOSS Exception | https://dev.mysql.com/downloads/connector/j/ |
| Lombok | 1.18.42 | MIT | https://projectlombok.org/ |
| JJWT | 0.12.3 | Apache-2.0 | https://github.com/jwtk/jjwt |
| Hibernate Validator | 8.0.1.Final | Apache-2.0 | https://hibernate.org/validator/ |
| Jakarta Validation API | 3.0.2 | Apache-2.0 | https://beanvalidation.org/ |
| Jakarta Annotation API | 2.1.1 | EPL-2.0 或 GPL-2.0 with Classpath Exception | https://github.com/eclipse-ee4j/common-annotations-api |
| SnakeYAML | 2.2 | Apache-2.0 | https://bitbucket.org/snakeyaml/snakeyaml/ |
| Logback | 1.4.14 | EPL-1.0 或 LGPL-2.1 | https://logback.qos.ch/ |
| SLF4J API | 2.0.13 | MIT | https://www.slf4j.org/ |
| Log4j API / Log4j-to-SLF4J | 2.21.1 | Apache-2.0 | https://logging.apache.org/log4j/2.x/ |
| Micrometer | 1.12.5 | Apache-2.0 | https://micrometer.io/ |
| Classmate | 1.6.0 | Apache-2.0 | https://github.com/cowtowncoder/java-classmate |
| JBoss Logging | 3.5.3.Final | Apache-2.0 | https://github.com/jboss-logging/jboss-logging |

测试依赖（由 `spring-boot-starter-test` 引入，本次未逐一单独列版本）：Spring Boot Test（Apache-2.0）、JUnit Jupiter（EPL-2.0）、AssertJ（Apache-2.0）、Mockito（MIT）、Hamcrest（BSD-3-Clause）、JsonPath（Apache-2.0）、JsonAssert（Apache-2.0）、XMLUnit（BSD-3-Clause）等，具体以 Maven 依赖树与各 POM 许可证为准。

## 管理端（npm，含传递依赖）

直接依赖及本次 `package-lock.json` 锁定版本：

| 组件 | 锁定版本 | 许可证 | 用途 |
| --- | --- | --- | --- |
| Vue | 3.5.43 | MIT | 前端框架 |
| Vue Router | 4.6.4 | MIT | 路由 |
| Pinia | 2.3.1 | MIT | 状态管理 |
| Element Plus | 2.14.6 | MIT | UI 组件库 |
| Axios | 1.20.0 | MIT | HTTP 客户端 |
| Vite | 6.4.6 | MIT | 开发/构建工具 |
| @vitejs/plugin-vue | 5.2.4 | MIT | Vue Vite 插件 |

锁文件共登记 136 个 package 条目，其中 132 个为 MIT；其余为 `entities`（BSD-2-Clause）、`normalize-wheel-es`（BSD-3-Clause）、`source-map-js`（BSD-3-Clause）、`picocolors`（ISC）。完整名称、版本与完整性校验值见 `admin-vue/package-lock.json`，许可文本随各 npm 包分发。

## 微信小程序

小程序目录仅包含项目自有 WXML/WXSS/JS/JSON 源码，不包含第三方组件库或素材；运行于微信开发者工具/微信客户端，须遵守微信平台相关协议。小程序配置中的 `appid` 与接口域名为占位值，发布前需替换为自有配置。
