package com.spendsense.backend.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.spendsense.backend.entity.Category;

public interface CategoryRepository extends JpaRepository<Category, UUID> {
    @org.springframework.data.jpa.repository.Query("select c from Category c where c.archived = false and (c.owner is null or c.owner.id = :ownerId) order by c.name, c.id")
    List<Category> findAvailableForOwner(@org.springframework.data.repository.query.Param("ownerId") UUID ownerId);
	List<Category> findAllByOwnerIsNullAndSystemDefaultTrueAndArchivedFalseOrderByNameAsc();
}
