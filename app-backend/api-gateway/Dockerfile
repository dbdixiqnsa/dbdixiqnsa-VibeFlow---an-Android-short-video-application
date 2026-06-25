FROM phenompeople/openjdk17:latest

WORKDIR /app

ENV TZ=Asia/Shanghai
RUN ln -snf /usr/share/zoneinfo/$TZ /etc/localtime && echo $TZ > /etc/timezone
# 安装 curl，供健康检查等使用
RUN apt-get update && apt-get install -y curl && rm -rf /var/lib/apt/lists/*
# 复制 Maven 构建产物
COPY target/api-gateway-1.0.0-SNAPSHOT.jar app.jar

EXPOSE 8080

ENV JAVA_OPTS="-Xmx512m -Xms256m -XX:+UseG1GC -XX:+UseContainerSupport"

CMD ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]

