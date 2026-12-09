# CountDiary 后端镜像：eclipse-temurin 17 JRE + Alpine，运行时仅需一个可执行 fat jar
# 构建前置（本地先打包）：
#   mvn -f backend/pom.xml -DskipTests package
# 构建镜像：
#   docker build -f backend/Dockerfile -t countdiary-backend:latest backend
FROM eclipse-temurin:17-jre-alpine

# 容器内时区固定为 Asia/Shanghai：项目所有月份/日期口径与 SQLite 的 datetime('now','localtime') 都依赖系统时区
RUN apk add --no-cache tzdata \
    && cp /usr/share/zoneinfo/Asia/Shanghai /etc/localtime \
    && echo "Asia/Shanghai" > /etc/timezone

WORKDIR /app

# SQLite 数据目录：必须用绝对路径 DB_PATH，避免相对 ./student_ledger.db 随 WORKDIR 落到镜像层里
# 生产部署务必通过环境变量覆盖 JWT_SECRET（至少 32 字节随机密钥）
ENV TZ=Asia/Shanghai \
    LANG=C.UTF-8 \
    DB_PATH=/data/student_ledger.db \
    JWT_SECRET=change-this-secret-key-in-production-32bytes

RUN mkdir -p /data

# jar 由本机 mvn package 产出，构建上下文为 backend/
ARG JAR_FILE=target/student-ledger-backend-0.0.1-SNAPSHOT.jar
COPY ${JAR_FILE} /app/app.jar

VOLUME ["/data"]
EXPOSE 8080

ENTRYPOINT ["java", \
            "-Xms128m", "-Xmx384m", "-XX:+UseSerialGC", \
            "-Dfile.encoding=UTF-8", "-Duser.timezone=Asia/Shanghai", \
            "-jar", "/app/app.jar"]
