package com.tiktok.admin.service;

import com.tiktok.admin.entity.SensitiveWord;
import com.tiktok.admin.repository.SensitiveWordRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * 敏感词管理服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SensitiveWordService {

    private final SensitiveWordRepository sensitiveWordRepository;

    /**
     * 分页查询敏感词
     */
    public Page<SensitiveWord> getSensitiveWords(Pageable pageable) {
        return sensitiveWordRepository.findAll(pageable);
    }

    /**
     * 根据状态查询敏感词
     */
    public Page<SensitiveWord> getSensitiveWordsByStatus(Integer status, Pageable pageable) {
        return sensitiveWordRepository.findByStatus(status, pageable);
    }

    /**
     * 获取所有启用的敏感词
     */
    public List<SensitiveWord> getAllEnabledSensitiveWords() {
        return sensitiveWordRepository.findByStatus(SensitiveWord.STATUS_ENABLED);
    }

    /**
     * 根据ID获取敏感词
     */
    public Optional<SensitiveWord> getSensitiveWordById(Long id) {
        return sensitiveWordRepository.findById(id);
    }

    /**
     * 根据敏感词内容查询
     */
    public Optional<SensitiveWord> getSensitiveWordByWord(String word) {
        return sensitiveWordRepository.findByWord(word);
    }

    /**
     * 根据分类查询敏感词
     */
    public List<SensitiveWord> getSensitiveWordsByCategory(String category) {
        return sensitiveWordRepository.findByCategory(category);
    }

    /**
     * 创建敏感词
     */
    @Transactional
    public SensitiveWord createSensitiveWord(String word, String category, Integer status) {
        // 检查敏感词是否已存在
        if (sensitiveWordRepository.findByWord(word).isPresent()) {
            throw new RuntimeException("敏感词已存在: " + word);
        }

        SensitiveWord sensitiveWord = new SensitiveWord();
        sensitiveWord.setWord(word);
        sensitiveWord.setCategory(category);
        sensitiveWord.setStatus(status != null ? status : SensitiveWord.STATUS_ENABLED);

        SensitiveWord saved = sensitiveWordRepository.save(sensitiveWord);
        log.info("创建敏感词: id={}, word={}", saved.getId(), word);
        return saved;
    }

    /**
     * 更新敏感词
     */
    @Transactional
    public SensitiveWord updateSensitiveWord(Long id, String word, String category, Integer status) {
        Optional<SensitiveWord> existingOpt = sensitiveWordRepository.findById(id);
        if (existingOpt.isEmpty()) {
            throw new RuntimeException("敏感词不存在: " + id);
        }

        SensitiveWord sensitiveWord = existingOpt.get();

        // 如果修改了词内容，检查是否与其他词重复
        if (word != null && !word.equals(sensitiveWord.getWord())) {
            if (sensitiveWordRepository.findByWord(word).isPresent()) {
                throw new RuntimeException("敏感词已存在: " + word);
            }
            sensitiveWord.setWord(word);
        }

        if (category != null) {
            sensitiveWord.setCategory(category);
        }

        if (status != null) {
            sensitiveWord.setStatus(status);
        }

        SensitiveWord saved = sensitiveWordRepository.save(sensitiveWord);
        log.info("更新敏感词: id={}", id);
        return saved;
    }

    /**
     * 删除敏感词
     */
    @Transactional
    public void deleteSensitiveWord(Long id) {
        if (!sensitiveWordRepository.existsById(id)) {
            throw new RuntimeException("敏感词不存在: " + id);
        }
        sensitiveWordRepository.deleteById(id);
        log.info("删除敏感词: id={}", id);
    }

    /**
     * 批量删除敏感词
     */
    @Transactional
    public void deleteSensitiveWords(List<Long> ids) {
        sensitiveWordRepository.deleteAllById(ids);
        log.info("批量删除敏感词: ids={}", ids);
    }

    /**
     * 检查文本是否包含敏感词
     */
    public String checkSensitiveWords(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }

        List<SensitiveWord> enabledWords = getAllEnabledSensitiveWords();
        for (SensitiveWord word : enabledWords) {
            if (text.contains(word.getWord())) {
                return word.getWord();
            }
        }
        return null;
    }

    /**
     * 检查文本是否包含敏感词，返回所有匹配的敏感词
     */
    public List<String> checkAllSensitiveWords(String text) {
        if (text == null || text.isEmpty()) {
            return List.of();
        }

        List<SensitiveWord> enabledWords = getAllEnabledSensitiveWords();
        return enabledWords.stream()
                .filter(word -> text.contains(word.getWord()))
                .map(SensitiveWord::getWord)
                .toList();
    }
}
