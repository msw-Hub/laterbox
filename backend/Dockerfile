# 백엔드 이미지. 화면도 함께 빌드해 넣어 api 하나가 화면과 API를 같은 주소로 준다(PRD 8장, Task 105).
# 빌드 기준 폴더는 저장소 맨 위다(infra/docker-compose.yml의 build.context). 보낼 파일은 맨 위 .dockerignore가 정한다.
# Node 24.19.0, Corretto 17.0.21은 개발 PC·GitHub Actions와 같은 버전이다(docs/TECH.md 3절)

# 1. 화면 빌드: 패키지 목록을 먼저 복사해 화면 코드만 바뀌면 npm ci 단계를 다시 쓰게 한다.
#    Node는 이 단계에서만 쓰고 최종 이미지에는 들어가지 않는다(노트북에 Node를 설치하지 않는다)
FROM node:24.19.0-bookworm-slim AS frontend
WORKDIR /web
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend ./
RUN npm run build

# 2. 백엔드 빌드: 의존성을 먼저 받아 두어 코드만 바뀌면 이 단계를 다시 쓰게 한다
FROM amazoncorretto:17.0.21-al2023 AS build
# gradlew가 쓰는 xargs가 이 이미지에 없어 설치한다
RUN dnf install -y -q findutils && dnf clean all
WORKDIR /src
COPY backend/gradlew backend/settings.gradle backend/build.gradle ./
COPY backend/gradle gradle
RUN ./gradlew --no-daemon -q dependencies > /dev/null
COPY backend/src src
# 화면 빌드 결과를 정적 파일 폴더에 넣는다. 의존성 단계 뒤에 두어 화면만 고쳐도 의존성을 다시 받지 않는다
COPY --from=frontend /web/dist src/main/resources/static
RUN ./gradlew --no-daemon bootJar

# 3. 실행: 빌드 도구 없이 jar만 담고, root가 아닌 사용자로 실행한다
FROM amazoncorretto:17.0.21-al2023-headless
WORKDIR /app
COPY --from=build /src/build/libs/*.jar app.jar
USER 65534
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
