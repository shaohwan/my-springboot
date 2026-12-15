package com.demo.daniel.util;

import com.demo.daniel.model.entity.User;
import jakarta.persistence.criteria.Predicate;
import lombok.experimental.UtilityClass;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

@UtilityClass
public class UserSpecifications {

    public static Specification<User> buildSpecification(String username, String email, String phone, Integer gender,
                                                         Collection<Long> orgIds) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (StringUtils.isNotEmpty(username)) {
                predicates.add(criteriaBuilder.like(
                        criteriaBuilder.lower(root.get("username")),
                        "%" + username.toLowerCase() + "%"));
            }

            if (StringUtils.isNotEmpty(email)) {
                predicates.add(criteriaBuilder.like(
                        criteriaBuilder.lower(root.get("email")),
                        "%" + email.toLowerCase() + "%"));
            }

            if (StringUtils.isNotEmpty(phone)) {
                predicates.add(criteriaBuilder.like(
                        root.get("phone"),
                        "%" + phone + "%"));
            }

            if (gender != null) {
                Predicate equals = criteriaBuilder.equal(root.get("gender"), gender);
                // 存量用户没填过性别,库里是 NULL,按"未知"筛选时要一并算上
                if (Integer.valueOf(2).equals(gender)) {
                    predicates.add(criteriaBuilder.or(equals, criteriaBuilder.isNull(root.get("gender"))));
                } else {
                    predicates.add(equals);
                }
            }

            // 选中父机构时连同子孙机构的人员一起查出
            if (orgIds != null && !orgIds.isEmpty()) {
                predicates.add(root.get("org").get("id").in(orgIds));
            }

            predicates.add(criteriaBuilder.equal(root.get("superAdmin"), false));

            return criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }
}
