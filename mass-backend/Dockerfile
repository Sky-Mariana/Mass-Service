# 第一阶段：使用带 JDK 21 的 Maven 镜像编译项目。
FROM maven:3.9.12-eclipse-temurin-21 AS build
# 容器内的构建工作目录。
WORKDIR /workspace
# 复制构建定义与源码，生成独立可运行的 Spring Boot JAR。
COPY pom.xml .
COPY src src
# 构建镜像时打包；单元和集成测试应在构建镜像之前单独完成。
RUN mvn -B -ntp package -DskipTests

# 第二阶段：运行镜像只保留 Java 21 运行环境和应用 JAR。
FROM eclipse-temurin:21-jre
# 应用运行目录。
WORKDIR /app
# 从构建阶段取出 JAR，不把 Maven、源码和构建缓存带入运行镜像。
COPY --from=build /workspace/target/mass-service-0.0.1-SNAPSHOT.jar app.jar
# 使用指定的非 root 用户和用户组运行 Java 进程。
USER 10001:10001
# 声明应用默认 HTTP 端口；对宿主机开放端口仍需由容器启动参数配置。
EXPOSE 8080
# 统一 JVM 默认时区为 UTC，以 java -jar 启动后端服务。
ENTRYPOINT ["java","-Duser.timezone=UTC","-jar","/app/app.jar"]
