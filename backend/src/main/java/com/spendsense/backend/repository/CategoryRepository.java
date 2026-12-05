package com.spendsense.backend.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.spendsense.backend.entity.Category;

public interface CategoryRepository extends JpaRepository<Category, UUID> {
	List<Category> findAllByOwnerIsNullAndSystemDefaultTrueAndArchivedFalseOrderByNameAsc();
}
