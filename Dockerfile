FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
COPY elm-point-service elm-point-service
COPY elm-wallet-service elm-wallet-service
COPY elm-common elm-common
COPY elm-api elm-api
COPY elm-account-service elm-account-service
COPY elm-shop-service elm-shop-service
COPY elm-coupon-service elm-coupon-service
COPY elm-trade-service elm-trade-service
COPY elm-gateway elm-gateway
COPY elm-agent-service elm-agent-service
COPY elm-alert-service elm-alert-service
RUN --mount=type=cache,target=/root/.m2 mvn -B -Dmaven.test.skip=true package

FROM eclipse-temurin:17-jre
ARG SERVICE
WORKDIR /app
ENV TZ=Asia/Shanghai
COPY --from=build /src/${SERVICE}/target/${SERVICE}-*.jar /app/service.jar
ENTRYPOINT ["java", "-jar", "/app/service.jar"]
