package com.demo.daniel.util;

import com.demo.daniel.model.entity.Notice;
import com.demo.daniel.model.entity.NoticeRead;
import com.demo.daniel.model.entity.NoticeReceiver;
import com.demo.daniel.model.entity.NoticeStatus;
import jakarta.persistence.criteria.*;
import lombok.experimental.UtilityClass;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

@UtilityClass
public class NoticeSpecifications {

    /**
     * 管理端列表:按标题、状态筛选
     */
    public static Specification<Notice> buildSpecification(String title, NoticeStatus status) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (StringUtils.isNotEmpty(title)) {
                predicates.add(criteriaBuilder.like(
                        criteriaBuilder.lower(root.get("title")),
                        "%" + title.toLowerCase() + "%"));
            }

            if (status != null) {
                predicates.add(criteriaBuilder.equal(root.get("status"), status));
            }

            return criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }

    /**
     * 我看得到的公告:已发布,且没配接收对象或者我命中接收部门/接收人
     * orgIds 传当前用户所属机构及其全部上级,选中父部门即覆盖下级
     * read 为 true/false 时按已读未读过滤,为 null 则不限
     */
    public static Specification<Notice> buildMineSpecification(Long userId, Collection<Long> orgIds,
                                                               String title, NoticeStatus status,
                                                               Boolean read) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(criteriaBuilder.equal(root.get("status"), NoticeStatus.PUBLISHED));

            if (StringUtils.isNotEmpty(title)) {
                predicates.add(criteriaBuilder.like(
                        criteriaBuilder.lower(root.get("title")),
                        "%" + title.toLowerCase() + "%"));
            }

            if (status != null) {
                predicates.add(criteriaBuilder.equal(root.get("status"), status));
            }

            // 没配接收对象 = 全员可见,否则要命中我这个人或我所在的部门
            predicates.add(criteriaBuilder.or(
                    notTargeted(root, query, criteriaBuilder),
                    hitReceiver(root, query, criteriaBuilder, userId, orgIds)));

            // 在站内消息里删过的不再展示
            predicates.add(criteriaBuilder.not(dismissed(root, query, criteriaBuilder, userId)));

            if (Boolean.FALSE.equals(read)) {
                predicates.add(criteriaBuilder.not(hasRead(root, query, criteriaBuilder, userId)));
            } else if (Boolean.TRUE.equals(read)) {
                predicates.add(hasRead(root, query, criteriaBuilder, userId));
            }

            return criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }

    // 一条接收对象都没配
    private static Predicate notTargeted(Root<Notice> root, CriteriaQuery<?> query, CriteriaBuilder criteriaBuilder) {
        Subquery<Long> subquery = query.subquery(Long.class);
        Root<NoticeReceiver> receiver = subquery.from(NoticeReceiver.class);
        subquery.select(receiver.get("id"))
                .where(criteriaBuilder.equal(receiver.get("noticeId"), root.get("id")));
        return criteriaBuilder.not(criteriaBuilder.exists(subquery));
    }

    private static Predicate hitReceiver(Root<Notice> root, CriteriaQuery<?> query,
                                         CriteriaBuilder criteriaBuilder, Long userId, Collection<Long> orgIds) {
        Subquery<Long> subquery = query.subquery(Long.class);
        Root<NoticeReceiver> receiver = subquery.from(NoticeReceiver.class);

        // 命中接收人,或者命中接收部门(选中上级部门时下级的人也能看到)
        List<Predicate> targets = new ArrayList<>();
        targets.add(criteriaBuilder.and(
                criteriaBuilder.equal(receiver.get("type"), NoticeReceiver.TYPE_USER),
                criteriaBuilder.equal(receiver.get("targetId"), userId)));
        if (orgIds != null && !orgIds.isEmpty()) {
            targets.add(criteriaBuilder.and(
                    criteriaBuilder.equal(receiver.get("type"), NoticeReceiver.TYPE_ORG),
                    receiver.get("targetId").in(orgIds)));
        }

        subquery.select(receiver.get("id"))
                .where(criteriaBuilder.and(
                        criteriaBuilder.equal(receiver.get("noticeId"), root.get("id")),
                        criteriaBuilder.or(targets.toArray(new Predicate[0]))));
        return criteriaBuilder.exists(subquery);
    }

    // 已读 = 有一条没被删除的阅读记录
    private static Predicate hasRead(Root<Notice> root, CriteriaQuery<?> query,
                                     CriteriaBuilder criteriaBuilder, Long userId) {
        return readRecordExists(root, query, criteriaBuilder, userId, Boolean.FALSE);
    }

    // 用户在站内消息里自己删掉的公告
    private static Predicate dismissed(Root<Notice> root, CriteriaQuery<?> query,
                                       CriteriaBuilder criteriaBuilder, Long userId) {
        return readRecordExists(root, query, criteriaBuilder, userId, Boolean.TRUE);
    }

    private static Predicate readRecordExists(Root<Notice> root, CriteriaQuery<?> query,
                                              CriteriaBuilder criteriaBuilder, Long userId, Boolean deleted) {
        Subquery<Long> subquery = query.subquery(Long.class);
        Root<NoticeRead> read = subquery.from(NoticeRead.class);
        // 加字段之前写入的记录 deleted 为 NULL,当作未删除处理
        Predicate flag = Boolean.TRUE.equals(deleted)
                ? criteriaBuilder.equal(read.get("deleted"), Boolean.TRUE)
                : criteriaBuilder.or(
                        criteriaBuilder.equal(read.get("deleted"), Boolean.FALSE),
                        criteriaBuilder.isNull(read.get("deleted")));
        subquery.select(read.get("id"))
                .where(criteriaBuilder.and(
                        criteriaBuilder.equal(read.get("noticeId"), root.get("id")),
                        criteriaBuilder.equal(read.get("userId"), userId),
                        flag));
        return criteriaBuilder.exists(subquery);
    }
}
