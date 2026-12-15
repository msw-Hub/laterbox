# 백엔드 이미지. Corretto 17.0.21은 개발 PC·GitHub Actions와 같은 버전이다(docs/TECH.md 3절)

# 1. 빌드: 의존성을 먼저 받아 두어 코드만 바뀌면 이 단계를 다시 쓰게 한다
FROM amazoncorretto:17.0.21-al2023 AS build
# gradlew가 쓰는 xargs가 이 이미지에 없어 설치한다
RUN dnf install -y -q findutils && dnf clean all
WORKDIR /src
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
RUN ./gradlew --no-daemon -q dependencies > /dev/null
COPY src src
RUN ./gradlew --no-daemon bootJar

# 2. 실행: 빌드 도구 없이 jar만 담고, root가 아닌 사용자로 실행한다
FROM amazoncorretto:17.0.21-al2023-headless
WORKDIR /app
COPY --from=build /src/build/libs/*.jar app.jar
USER 65534
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
