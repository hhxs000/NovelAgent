# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## 开发准则
* 你必须使用中文注释
* 修改或者编写代码后需要加上对应的注释
* 我现在开发的是一个AI辅助写小说平台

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
