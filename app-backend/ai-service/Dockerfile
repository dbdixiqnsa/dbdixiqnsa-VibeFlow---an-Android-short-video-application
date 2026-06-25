# 使用包含 JDK 的基础镜像，避免每次重新下载
FROM phenompeople/openjdk17:latest

# 设置工作目录
WORKDIR /app

# 设置时区
ENV TZ=Asia/Shanghai
RUN ln -snf /usr/share/zoneinfo/$TZ /etc/localtime && echo $TZ > /etc/timezone

# 设置UTF-8编码
ENV LANG=C.UTF-8
ENV LC_ALL=C.UTF-8
ENV JAVA_TOOL_OPTIONS="-Dfile.encoding=UTF8 -Duser.timezone=Asia/Shanghai"

# 安装 curl 和 CA 证书，并确保 Java trust store 有有效的证书
RUN apt-get update && apt-get install -y curl ca-certificates-java && \
    dpkg --configure -a && \
    update-ca-certificates && \
    mkdir -p /opt/truststore && \
    if [ -f /etc/ssl/certs/java/cacerts ]; then \
        cp /etc/ssl/certs/java/cacerts /opt/truststore/cacerts; \
    elif [ -f /usr/lib/jvm/java-17-openjdk-amd64/jre/lib/security/cacerts ]; then \
        cp /usr/lib/jvm/java-17-openjdk-amd64/jre/lib/security/cacerts /opt/truststore/cacerts; \
    else \
        cp $(find /usr -name cacerts -type f 2>/dev/null | head -1) /opt/truststore/cacerts 2>/dev/null || true; \
    fi && \
    rm -rf /var/lib/apt/lists/*

# 复制已构建的JAR文件
COPY target/*.jar app.jar

# 暴露端口
EXPOSE 8092

# 设置JVM参数
ENV JAVA_OPTS="-Xmx512m -Xms256m -XX:+UseG1GC -XX:+UseContainerSupport"

# 启动应用，使用自定义 trust store
CMD ["sh", "-c", "java -Djavax.net.ssl.trustStore=/opt/truststore/cacerts -Djavax.net.ssl.trustStorePassword=changeit $JAVA_OPTS -jar app.jar"]
