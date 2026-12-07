# syntax=docker/dockerfile:1
# ─────────────────────────────────────────────────────────────────────────────
# 正式環境的容器映像（README〈部署〉）：
#   docker build -t sslecture-backend .
# 執行時以環境變數設定（.env.example），預設啟用 prod profile。
# ─────────────────────────────────────────────────────────────────────────────

# ── 建置：以 Maven Wrapper 打包，不跑測試（測試在 CI 的 MySQL 上執行） ─────────
FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
# 先只複製 Maven 設定並下載依賴，程式碼改動時可沿用這一層的快取
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline
COPY src src
# 打包後拆成分層（依賴、程式），之後只改程式碼時映像的依賴層不必重傳
RUN ./mvnw -B -q -DskipTests package \
 && cp target/sslecture-backend-*.jar app.jar \
 && java -Djarmode=tools -jar app.jar extract --layers --launcher --destination extracted

# ── 執行：只有 JRE，以非 root 帳號執行 ────────────────────────────────────────
FROM eclipse-temurin:25-jre
RUN useradd --system --uid 10001 --home-dir /app --shell /usr/sbin/nologin sslecture
WORKDIR /app
COPY --from=build /src/extracted/dependencies/ ./
COPY --from=build /src/extracted/spring-boot-loader/ ./
COPY --from=build /src/extracted/snapshot-dependencies/ ./
COPY --from=build /src/extracted/application/ ./
USER sslecture

# JAVA_TOOL_OPTIONS：依容器的記憶體上限調整 Java 的記憶體，記憶體不足時直接結束讓平台重啟
ENV SPRING_PROFILES_ACTIVE=prod \
    TZ=UTC \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
# 健康檢查：映像裡沒有 curl，以 bash 的 /dev/tcp 直接問 /actuator/health 是否為 UP。
# 第一次啟動時 Liquibase 會建表，所以給較長的啟動時間
HEALTHCHECK --interval=15s --timeout=5s --start-period=90s --retries=5 \
  CMD ["bash", "-c", "exec 3<>/dev/tcp/127.0.0.1/8080 && printf 'GET /actuator/health HTTP/1.0\\r\\nHost: localhost\\r\\n\\r\\n' >&3 && grep -q '\"status\":\"UP\"' <&3"]
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
