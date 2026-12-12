# 第一阶段：Maven 构建出可执行 jar
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
# 国内网络直连 Maven Central 很慢，换阿里云镜像源
COPY maven-settings.xml /root/.m2/settings.xml
COPY pom.xml .
RUN mvn -q -B dependency:go-offline   # 先单独拷 pom 装依赖，充分利用镜像层缓存
COPY src src
RUN mvn -q -B package -DskipTests

# 第二阶段：只带运行时，镜像瘦一个数量级
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
