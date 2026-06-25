package com.tiktok.merchant.repository;

import com.tiktok.merchant.entity.Categories;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CategoryRepository extends JpaRepository<Categories, Long> {

    List<Categories> findByStoreIdAndIsActive(Long storeId, Byte isActive);

    @Query("SELECT c FROM Categories c WHERE c.storeId = :storeId AND c.name = :name")
    Optional<Categories> findByStoreIdAndName(@Param("storeId") Long storeId, @Param("name") String name);
}