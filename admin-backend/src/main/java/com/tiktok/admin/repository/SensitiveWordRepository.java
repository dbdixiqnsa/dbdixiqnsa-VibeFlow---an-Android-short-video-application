package com.tiktok.admin.repository;

import com.tiktok.admin.entity.SensitiveWord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SensitiveWordRepository extends JpaRepository<SensitiveWord, Long> {
    
    // 根据敏感词内容查询
    Optional<SensitiveWord> findByWord(String word);
    
    // 根据状态查询敏感词列表
    Page<SensitiveWord> findByStatus(Integer status, Pageable pageable);
    
    // 查询所有启用的敏感词
    List<SensitiveWord> findByStatus(Integer status);
    
    // 根据分类查询敏感词
    List<SensitiveWord> findByCategory(String category);
    
    // 根据分类和状态查询敏感词
    List<SensitiveWord> findByCategoryAndStatus(String category, Integer status);
    
    // 检查敏感词是否存在
    boolean existsByWord(String word);
    
    // 根据ID和状态查询
    Optional<SensitiveWord> findByIdAndStatus(Long id, Integer status);
}
