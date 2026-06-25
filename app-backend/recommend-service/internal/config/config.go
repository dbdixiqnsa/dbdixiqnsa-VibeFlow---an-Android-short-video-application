package config

import (
	"os"
	"strings"
)

type Config struct {
	Server   ServerConfig
	Database DatabaseConfig
	Redis    RedisConfig
	OSS      OSSConfig
	Nacos    NacosConfig
}

type ServerConfig struct {
	Port         int    `mapstructure:"port"`
	Env          string `mapstructure:"env"`
	ReadTimeout  int    `mapstructure:"read_timeout"`
	WriteTimeout int    `mapstructure:"write_timeout"`
}

type DatabaseConfig struct {
	Host     string `mapstructure:"host"`
	Port     int    `mapstructure:"port"`
	User     string `mapstructure:"user"`
	Password string `mapstructure:"password"`
	Database string `mapstructure:"database"`
}

type RedisConfig struct {
	Host     string `mapstructure:"host"`
	Port     int    `mapstructure:"port"`
	Password string `mapstructure:"password"`
	Database int    `mapstructure:"database"`
}

type OSSConfig struct {
	AccessKeyID     string `mapstructure:"access_key_id"`
	AccessKeySecret string `mapstructure:"access_key_secret"`
	BucketName      string `mapstructure:"bucket_name"`
	Region          string `mapstructure:"region"`
	Endpoint        string `mapstructure:"endpoint"`
}

type NacosConfig struct {
	ServerAddr  string  `mapstructure:"server_addr"`
	ServerHost  string  `mapstructure:"server_host"`
	Namespace   string  `mapstructure:"namespace"`
	ServiceName string  `mapstructure:"service_name"`
	IP          string  `mapstructure:"ip"`
	Weight      float64 `mapstructure:"weight"`
	Cluster     string  `mapstructure:"cluster"`
	Group       string  `mapstructure:"group"`
}

func Load() (*Config, error) {
	// 解析 Nacos 服务器地址
	nacosAddr := getEnv("NACOS_SERVER_ADDR", "localhost:8848")
	nacosHost, _ := parseHostPort(nacosAddr, 8848)

	return &Config{
		Server: ServerConfig{
			Port:         getEnvInt("SERVER_PORT", 8085),
			Env:          getEnv("GIN_MODE", "release"),
			ReadTimeout:  30,
			WriteTimeout: 30,
		},
		Database: DatabaseConfig{
			Host:     getEnv("DB_HOST", "localhost"),
			Port:     getEnvInt("DB_PORT", 3307),
			User:     getEnv("DB_USER", "root"),
			Password: getEnv("DB_PASSWORD", "nacos"),
			Database: getEnv("DB_NAME", "tiktok_db"),
		},
		Redis: RedisConfig{
			Host:     getEnv("REDIS_HOST", "localhost"),
			Port:     getEnvInt("REDIS_PORT", 6379),
			Password: getEnv("REDIS_PASSWORD", ""),
			Database: 0,
		},
		OSS: OSSConfig{
			AccessKeyID:     getEnv("OSS_ACCESS_KEY_ID", "your_oss_access_key_id"),
			AccessKeySecret: getEnv("OSS_ACCESS_KEY_SECRET", "your_oss_access_key_secret"),
			BucketName:      getEnv("OSS_BUCKET_NAME", "your_bucket_name"),
			Region:          getEnv("OSS_REGION", "your_region"),
			Endpoint:        getEnv("OSS_ENDPOINT", "https://oss-your-region.aliyuncs.com"),
		},
		Nacos: NacosConfig{
			ServerAddr:  nacosAddr,
			ServerHost:  nacosHost,
			Namespace:   getEnv("NACOS_NAMESPACE", "public"),
			ServiceName: getEnv("NACOS_SERVICE_NAME", "recommend-service"),
			IP:          getEnv("NACOS_IP", "localhost"),
			Weight:      1.0,
			Cluster:     getEnv("NACOS_CLUSTER", "DEFAULT"),
			Group:       getEnv("NACOS_GROUP", "DEFAULT_GROUP"),
		},
	}, nil
}

// parseHostPort 解析主机和端口
func parseHostPort(addr string, defaultPort int) (string, int) {
	if addr == "" {
		return "localhost", defaultPort
	}
	// 检查是否包含端口
	if idx := strings.LastIndex(addr, ":"); idx != -1 {
		host := addr[:idx]
		port := defaultPort
		if len(addr) > idx+1 {
			if p, err := parsePort(addr[idx+1:]); err == nil {
				port = p
			}
		}
		return host, port
	}
	return addr, defaultPort
}

// parsePort 解析端口号
func parsePort(portStr string) (int, error) {
	var port int
	for _, c := range portStr {
		if c >= '0' && c <= '9' {
			port = port*10 + int(c-'0')
		} else {
			break
		}
	}
	if port <= 0 || port > 65535 {
		return 0, nil
	}
	return port, nil
}

func getEnv(key, defaultValue string) string {
	if value := os.Getenv(key); value != "" {
		return value
	}
	return defaultValue
}

func getEnvInt(key string, defaultValue int) int {
	if value := os.Getenv(key); value != "" {
		var intValue int
		for _, c := range value {
			if c >= '0' && c <= '9' {
				intValue = intValue*10 + int(c-'0')
			}
		}
		if intValue > 0 {
			return intValue
		}
	}
	return defaultValue
}
