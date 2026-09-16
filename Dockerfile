# 后端镜像：第一阶段用 Maven 打包，第二阶段只留 JRE + jar，镜像小、不带源码
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
# 国内服务器拉中央仓库慢，走阿里云镜像
RUN mkdir -p /root/.m2 && printf '%s\n' \
    '<settings><mirrors><mirror><id>aliyun</id><mirrorOf>central</mirrorOf>' \
    '<url>https://maven.aliyun.com/repository/public</url></mirror></mirrors></settings>' \
    > /root/.m2/settings.xml
# 先拷 pom 单独下依赖，源码改动时这一层能命中缓存
COPY pom.xml .
COPY elm-common/pom.xml elm-common/
COPY elm-account/pom.xml elm-account/
COPY elm-shop/pom.xml elm-shop/
COPY elm-coupon/pom.xml elm-coupon/
COPY elm-trade/pom.xml elm-trade/
COPY elm-app/pom.xml elm-app/
RUN mvn -q -B dependency:go-offline -DskipTests || true
COPY elm-common elm-common
COPY elm-account elm-account
COPY elm-shop elm-shop
COPY elm-coupon elm-coupon
COPY elm-trade elm-trade
COPY elm-app elm-app
RUN mvn -q -B -pl elm-app -am package -DskipTests

FROM eclipse-temurin:17-jre
WORKDIR /app
ENV TZ=Asia/Shanghai
COPY --from=build /src/elm-app/target/elm-app-1.0-SNAPSHOT.jar app.jar
# 上传图片落在这里，compose 里挂卷
RUN mkdir -p /app/uploads/images
EXPOSE 8080
ENTRYPOINT ["java", "-Xms256m", "-Xmx768m", "-jar", "app.jar"]
