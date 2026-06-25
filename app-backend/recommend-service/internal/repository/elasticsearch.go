package repository

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"os"
	"strconv"
	"strings"
	"time"

	"go.uber.org/zap"
)

// ElasticsearchConfig ES 配置
type ElasticsearchConfig struct {
	Host  string
	Port  int
	Index string
}

// ElasticsearchRepository ES 数据访问层
type ElasticsearchRepository struct {
	baseURL string
	client  *http.Client
	config  *ElasticsearchConfig
	logger  *zap.Logger
}

// VideoDocument ES 视频文档
type VideoDocument struct {
	ID            int64     `json:"id"`
	UserID        int64     `json:"userId"`
	Nickname      string    `json:"nickname"`
	Title         string    `json:"title"`
	Description   string    `json:"description"`
	Tags          string    `json:"tags"`
	Cover         string    `json:"cover"`
	VideoURL      string    `json:"videoUrl"`
	Duration      int64     `json:"duration"`
	ViewCount     int64     `json:"viewCount"`
	LikeCount     int64     `json:"likeCount"`
	CommentCount  int64     `json:"commentCount"`
	ShareCount    int64     `json:"shareCount"`
	FavoriteCount int64     `json:"favoriteCount"`
	HotScore      float64   `json:"hotScore"`
	Privacy       int       `json:"privacy"`
	Status        int       `json:"status"`
	AuditStatus   int       `json:"auditStatus"`
	CreatedAt     string    `json:"createdAt"`
	UpdatedAt     string    `json:"updatedAt"`
}

// NewElasticsearchRepository 创建 ES 仓库
func NewElasticsearchRepository(logger *zap.Logger) (*ElasticsearchRepository, error) {
	host := os.Getenv("ELASTICSEARCH_HOST")
	if host == "" {
		host = "localhost"
	}
	portStr := os.Getenv("ELASTICSEARCH_PORT")
	port := 9200
	if portStr != "" {
		if p, err := strconv.Atoi(portStr); err == nil {
			port = p
		}
	}

	repo := &ElasticsearchRepository{
		baseURL: fmt.Sprintf("http://%s:%d", host, port),
		client: &http.Client{
			Timeout: 30 * time.Second,
			Transport: &http.Transport{
				MaxIdleConnsPerHost: 10,
			},
		},
		config: &ElasticsearchConfig{
			Host:  host,
			Port:  port,
			Index: "tiktok_videos",
		},
		logger: logger,
	}

	return repo, nil
}

// Ping 检查 ES 连接
func (r *ElasticsearchRepository) Ping() error {
	resp, err := r.client.Get(r.baseURL)
	if err != nil {
		return fmt.Errorf("ES ping failed: %w", err)
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		return fmt.Errorf("ES ping error: status %d", resp.StatusCode)
	}
	return nil
}

// CreateIndex 创建索引（如果不存在）
func (r *ElasticsearchRepository) CreateIndex() error {
	// 检查索引是否存在
	resp, err := r.client.Head(fmt.Sprintf("%s/%s", r.baseURL, r.config.Index))
	if err != nil {
		return fmt.Errorf("failed to check index existence: %w", err)
	}
	resp.Body.Close()

	if resp.StatusCode == http.StatusOK {
		r.logger.Info(fmt.Sprintf("Index %s already exists", r.config.Index))
		return nil
	}

	// 创建索引
	mapping := `{
		"settings": {
			"number_of_shards": 1,
			"number_of_replicas": 0,
			"analysis": {
				"analyzer": {
					"ik_analyzer": {
						"type": "custom",
						"tokenizer": "ik_max_word",
						"filter": ["lowercase"]
					},
					"ik_search_analyzer": {
						"type": "custom",
						"tokenizer": "ik_smart",
						"filter": ["lowercase"]
					}
				}
			}
		},
		"mappings": {
			"properties": {
				"id": {"type": "long"},
				"userId": {"type": "long"},
				"nickname": {"type": "text", "analyzer": "ik_analyzer", "search_analyzer": "ik_search_analyzer"},
				"title": {"type": "text", "analyzer": "ik_analyzer", "search_analyzer": "ik_search_analyzer"},
				"description": {"type": "text", "analyzer": "ik_analyzer", "search_analyzer": "ik_search_analyzer"},
				"tags": {"type": "text", "analyzer": "ik_analyzer", "search_analyzer": "ik_search_analyzer"},
				"cover": {"type": "keyword"},
				"videoUrl": {"type": "keyword"},
				"duration": {"type": "long"},
				"viewCount": {"type": "long"},
				"likeCount": {"type": "long"},
				"commentCount": {"type": "long"},
				"shareCount": {"type": "long"},
				"favoriteCount": {"type": "long"},
				"hotScore": {"type": "double"},
				"privacy": {"type": "integer"},
				"status": {"type": "integer"},
				"auditStatus": {"type": "integer"},
				"createdAt": {"type": "date", "format": "yyyy-MM-dd'T'HH:mm:ss||epoch_millis"},
				"updatedAt": {"type": "date", "format": "yyyy-MM-dd'T'HH:mm:ss||epoch_millis"}
			}
		}
	}`

	req, err := http.NewRequest(http.MethodPut, fmt.Sprintf("%s/%s", r.baseURL, r.config.Index), strings.NewReader(mapping))
	if err != nil {
		return fmt.Errorf("failed to create request: %w", err)
	}
	req.Header.Set("Content-Type", "application/json")

	resp, err = r.client.Do(req)
	if err != nil {
		return fmt.Errorf("failed to create index: %w", err)
	}
	defer resp.Body.Close()

	if resp.StatusCode != http.StatusOK && resp.StatusCode != http.StatusCreated {
		body, _ := io.ReadAll(resp.Body)
		return fmt.Errorf("failed to create index: %s - %s", resp.Status, string(body))
	}

	r.logger.Info(fmt.Sprintf("Index %s created successfully", r.config.Index))
	return nil
}

// SearchVideos 搜索视频
func (r *ElasticsearchRepository) SearchVideos(keyword string, page, pageSize int) ([]VideoDocument, int64, error) {
	if keyword == "" {
		return []VideoDocument{}, 0, nil
	}

	from := (page - 1) * pageSize

	// 构建查询
	query := map[string]interface{}{
		"query": map[string]interface{}{
			"bool": map[string]interface{}{
				"must": []interface{}{
					map[string]interface{}{
						"multi_match": map[string]interface{}{
							"query":     keyword,
							"fields":    []string{"title^3", "tags^2", "description", "nickname"},
							"type":      "best_fields",
							"fuzziness": "AUTO",
						},
					},
				},
				"filter": []interface{}{
					map[string]interface{}{"term": map[string]interface{}{"status": 2}},
					map[string]interface{}{"term": map[string]interface{}{"auditStatus": 2}},
					map[string]interface{}{"term": map[string]interface{}{"privacy": 0}},
				},
			},
		},
		"from": from,
		"size": pageSize,
		"sort": []interface{}{
			map[string]interface{}{"_score": map[string]interface{}{"order": "desc"}},
			map[string]interface{}{"hotScore": map[string]interface{}{"order": "desc"}},
			map[string]interface{}{"viewCount": map[string]interface{}{"order": "desc"}},
		},
	}

	queryJSON, err := json.Marshal(query)
	if err != nil {
		return nil, 0, fmt.Errorf("failed to marshal query: %w", err)
	}

	url := fmt.Sprintf("%s/%s/_search?track_total_hits=true", r.baseURL, r.config.Index)
	req, err := http.NewRequestWithContext(context.Background(), http.MethodPost, url, bytes.NewReader(queryJSON))
	if err != nil {
		return nil, 0, fmt.Errorf("failed to create request: %w", err)
	}
	req.Header.Set("Content-Type", "application/json")

	r.logger.Info(fmt.Sprintf("ES query URL: %s", url))
	r.logger.Info(fmt.Sprintf("ES query body: %s", string(queryJSON)))

	resp, err := r.client.Do(req)
	if err != nil {
		return nil, 0, fmt.Errorf("failed to execute search: %w", err)
	}
	defer resp.Body.Close()

	r.logger.Info(fmt.Sprintf("ES search response status: %s", resp.Status))

	if resp.StatusCode != http.StatusOK {
		body, _ := io.ReadAll(resp.Body)
		r.logger.Info(fmt.Sprintf("ES search error response: %s", string(body)))
		return nil, 0, fmt.Errorf("search error: %s - %s", resp.Status, string(body))
	}

	// 解析响应
	var result struct {
		Hits struct {
			Total struct {
				Value int64 `json:"value"`
			} `json:"total"`
			Hits []struct {
				Source VideoDocument `json:"_source"`
			} `json:"hits"`
		} `json:"hits"`
	}

	if err := json.NewDecoder(resp.Body).Decode(&result); err != nil {
		return nil, 0, fmt.Errorf("failed to decode response: %w", err)
	}

	r.logger.Info(fmt.Sprintf("ES search raw response total: %d, hits: %d", result.Hits.Total.Value, len(result.Hits.Hits)))

	videos := make([]VideoDocument, 0, len(result.Hits.Hits))
	for _, hit := range result.Hits.Hits {
		videos = append(videos, hit.Source)
	}

	r.logger.Info(fmt.Sprintf("ES search completed: keyword=%s, total=%d, returned=%d", keyword, result.Hits.Total.Value, len(videos)))
	return videos, result.Hits.Total.Value, nil
}

// IndexVideo 索引单条视频
func (r *ElasticsearchRepository) IndexVideo(doc VideoDocument) error {
	data, err := json.Marshal(doc)
	if err != nil {
		return fmt.Errorf("failed to marshal document: %w", err)
	}

	url := fmt.Sprintf("%s/%s/_doc/%d?refresh=false", r.baseURL, r.config.Index, doc.ID)
	req, err := http.NewRequestWithContext(context.Background(), http.MethodPut, url, bytes.NewReader(data))
	if err != nil {
		return fmt.Errorf("failed to create request: %w", err)
	}
	req.Header.Set("Content-Type", "application/json")

	resp, err := r.client.Do(req)
	if err != nil {
		return fmt.Errorf("failed to index document: %w", err)
	}
	defer resp.Body.Close()

	if resp.StatusCode != http.StatusOK && resp.StatusCode != http.StatusCreated {
		body, _ := io.ReadAll(resp.Body)
		return fmt.Errorf("index error: %s - %s", resp.Status, string(body))
	}

	return nil
}

// DeleteVideo 删除视频索引
func (r *ElasticsearchRepository) DeleteVideo(id int64) error {
	url := fmt.Sprintf("%s/%s/_doc/%d?refresh=true", r.baseURL, r.config.Index, id)
	req, err := http.NewRequestWithContext(context.Background(), http.MethodDelete, url, nil)
	if err != nil {
		return fmt.Errorf("failed to create request: %w", err)
	}

	resp, err := r.client.Do(req)
	if err != nil {
		return fmt.Errorf("failed to delete document: %w", err)
	}
	defer resp.Body.Close()

	if resp.StatusCode != http.StatusOK && resp.StatusCode != http.StatusNotFound {
		body, _ := io.ReadAll(resp.Body)
		return fmt.Errorf("delete error: %s - %s", resp.Status, string(body))
	}

	return nil
}

// GetDocumentCount 获取文档数量
func (r *ElasticsearchRepository) GetDocumentCount() (int64, error) {
	url := fmt.Sprintf("%s/%s/_count", r.baseURL, r.config.Index)
	resp, err := r.client.Get(url)
	if err != nil {
		return 0, fmt.Errorf("failed to count documents: %w", err)
	}
	defer resp.Body.Close()

	if resp.StatusCode != http.StatusOK {
		return 0, fmt.Errorf("count error: status %d", resp.StatusCode)
	}

	var result struct {
		Count int64 `json:"count"`
	}
	if err := json.NewDecoder(resp.Body).Decode(&result); err != nil {
		return 0, fmt.Errorf("failed to decode count: %w", err)
	}

	return result.Count, nil
}

// GetAllDocuments 获取所有文档（不带过滤条件，用于调试）
func (r *ElasticsearchRepository) GetAllDocuments() ([]VideoDocument, int64, error) {
	query := map[string]interface{}{
		"query": map[string]interface{}{
			"match_all": map[string]interface{}{},
		},
		"size": 100,
	}

	queryJSON, err := json.Marshal(query)
	if err != nil {
		return nil, 0, fmt.Errorf("failed to marshal query: %w", err)
	}

	url := fmt.Sprintf("%s/%s/_search?track_total_hits=true", r.baseURL, r.config.Index)
	req, err := http.NewRequestWithContext(context.Background(), http.MethodPost, url, bytes.NewReader(queryJSON))
	if err != nil {
		return nil, 0, fmt.Errorf("failed to create request: %w", err)
	}
	req.Header.Set("Content-Type", "application/json")

	resp, err := r.client.Do(req)
	if err != nil {
		return nil, 0, fmt.Errorf("failed to execute search: %w", err)
	}
	defer resp.Body.Close()

	if resp.StatusCode != http.StatusOK {
		body, _ := io.ReadAll(resp.Body)
		return nil, 0, fmt.Errorf("search error: %s - %s", resp.Status, string(body))
	}

	var result struct {
		Hits struct {
			Total struct {
				Value int64 `json:"value"`
			} `json:"total"`
			Hits []struct {
				Source VideoDocument `json:"_source"`
			} `json:"hits"`
		} `json:"hits"`
	}

	if err := json.NewDecoder(resp.Body).Decode(&result); err != nil {
		return nil, 0, fmt.Errorf("failed to decode response: %w", err)
	}

	videos := make([]VideoDocument, 0, len(result.Hits.Hits))
	for _, hit := range result.Hits.Hits {
		videos = append(videos, hit.Source)
	}

	return videos, result.Hits.Total.Value, nil
}
