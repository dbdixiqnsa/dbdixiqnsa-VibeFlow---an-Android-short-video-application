package com.tiktok.merchant.repository;

import com.tiktok.merchant.entity.Stores;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface StoreRepository extends JpaRepository<Stores, Long> {

    Stores findByUserId(Long userId);
}