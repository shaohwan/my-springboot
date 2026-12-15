package com.demo.daniel.repository;

import com.demo.daniel.model.entity.Org;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface OrgRepository extends JpaRepository<Org, Long> {

    List<Org> findByParentId(Long parentId);

    boolean existsByParentId(Long parentId);
}
