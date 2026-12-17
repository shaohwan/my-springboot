package com.demo.daniel.repository;

import com.demo.daniel.model.entity.NoticeRead;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface NoticeReadRepository extends JpaRepository<NoticeRead, Long> {

    List<NoticeRead> findByUserIdAndNoticeIdIn(Long userId, Collection<Long> noticeIds);

    List<NoticeRead> findByNoticeIdIn(Collection<Long> noticeIds);

    void deleteByNoticeIdIn(Collection<Long> noticeIds);
}
