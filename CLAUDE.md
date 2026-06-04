# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## 开发准则


* 你必须使用中文注释
* 修改或者编写代码后需要加上对应的注释
* 我现在开发的是一个AI辅助写小说平台
* 你的工作流程是这样的：当我提出要求后你需要先查看或者编写对应的架构文档，架构文档放在devLogs文件夹下，在你读取或者编写完架构文档之后，你再去根据架构文档来编写代码，之后你需要对你写完的代码进行三次审查，每次审查在架构文档同级目录下先生成诊断文档，再依据诊断文档进行代码修改，如果代码已经没有什么大问题就不需要执行诊断一步
* 对于一些通用字段，比如redisStream的key,你只需要放在Constants接口中就好，我的意思就是将一些通用的常量字段保存在一个文件中就好



## Project Overview

NovelAgent — a Spring Boot 4.0.6 web application (Java 21). Early-stage project with minimal code. Base package: `com.hhxs.novelagent`.

## Build & Run Commands

```bash
# Build (skip tests)
./mvnw clean package -DskipTests

# Build with tests
./mvnw clean package

# Run the application
./mvnw spring-boot:run

# Run all tests
./mvnw test

# Run a single test class
./mvnw test -Dtest=NovelAgentApplicationTests

# Run a single test method
./mvnw test -Dtest=NovelAgentApplicationTests#contextLoads
```

On Windows, use `mvnw.cmd` instead of `./mvnw`.

## Tech Stack

- **Framework**: Spring Boot 4.0.6 (WebMVC)
- **Database**: PostgreSQL (runtime driver configured, no JPA/JDBC starter yet)
- **Cache/Store**: Spring Data Redis
- **Build**: Maven with wrapper
- **Java version**: 21
- **Lombok**: Annotation processing configured in maven-compiler-plugin for both compile and test-compile phases

## Architecture

Standard Spring Boot layout under `src/main/java/com/hhxs/novelagent/`. Configuration in `src/main/resources/application.yml`. The application name is `novel-agent`.

## Conventions

- Use Lombok annotations (`@Data`, `@Builder`, etc.) for boilerplate reduction — Lombok is excluded from the final jar via spring-boot-maven-plugin.
- Redis test support is available via `spring-boot-starter-data-redis-test`.
