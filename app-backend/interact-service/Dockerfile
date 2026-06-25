# 使用OpenJDK镜像作为基础镜像
FROM phenompeople/openjdk17:latest

# 设置工作目录
WORKDIR /app

# 设置时区
ENV TZ=Asia/Shanghai
RUN ln -snf /usr/share/zoneinfo/$TZ /etc/localtime && echo $TZ > /etc/timezone
# 安装 curl，供健康检查使用
RUN apt-get update && apt-get install -y curl && rm -rf /var/lib/apt/lists/*
# 复制Maven构建的JAR文件
COPY target/interact-service-1.0.0-SNAPSHOT.jar app.jar

# 暴露端口
EXPOSE 8083

# 设置JVM参数（会与环境变量中的 JAVA_OPTS 合并）
ENV JAVA_OPTS="-Xmx512m -Xms256m -XX:+UseG1GC -XX:+UseContainerSupport"

# 启动应用
CMD ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
