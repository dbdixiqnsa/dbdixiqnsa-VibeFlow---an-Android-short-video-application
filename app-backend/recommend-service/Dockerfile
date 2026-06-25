# 使用官方Go镜像 - 升级到1.23以支持prometheus客户端
FROM golang:1.23-alpine AS builder

# 设置工作目录
WORKDIR /app

# 设置Go代理以加速依赖下载
ENV GOPROXY=https://goproxy.cn,direct

# 安装git（Go模块需要）、ca-certificates、wget和tzdata
RUN apk --no-cache add ca-certificates tzdata wget git

# 设置时区
ENV TZ=Asia/Shanghai
RUN ln -snf /usr/share/zoneinfo/$TZ /etc/localtime && echo $TZ > /etc/timezone

# 先复制依赖文件并下载（利用Docker缓存）
COPY go.mod ./
COPY go.sum ./
RUN go mod download

# 复制源代码
COPY . .

# 构建应用
RUN CGO_ENABLED=0 GOOS=linux go build -o main .

# ============ 最终镜像（仅包含二进制文件）============
# 使用轻量级alpine镜像，仅包含运行时需要的最小依赖
FROM alpine:latest

# 安装必要的运行时依赖（ca-certificates用于HTTPS，tzdata用于时区）
RUN apk --no-cache add ca-certificates tzdata

# 设置时区
ENV TZ=Asia/Shanghai
RUN ln -snf /usr/share/zoneinfo/$TZ /etc/localtime && echo $TZ > /etc/timezone

# 从builder阶段复制编译好的二进制文件
WORKDIR /app
COPY --from=builder /app/main .

# 暴露端口
EXPOSE 8085

# 启动应用
CMD ["./main"]
