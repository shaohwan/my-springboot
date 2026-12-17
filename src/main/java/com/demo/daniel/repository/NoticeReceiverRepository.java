package com.demo.daniel.repository;

import com.demo.daniel.model.entity.NoticeReceiver;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface NoticeReceiverRepository extends JpaRepository<NoticeReceiver, Long> {

    List<NoticeReceiver> findByNoticeId(Long noticeId);

    void deleteByNoticeId(Long noticeId);

    void deleteByNoticeIdIn(Collection<Long> noticeIds);
}
