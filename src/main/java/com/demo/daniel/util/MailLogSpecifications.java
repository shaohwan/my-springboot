package com.demo.daniel.util;

import com.demo.daniel.model.entity.MailLog;
import jakarta.persistence.criteria.Predicate;
import lombok.experimental.UtilityClass;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

@UtilityClass
public class MailLogSpecifications {

    public static Specification<MailLog> buildSpecification(String username, String toAddresses, String subject,
                                                            Integer status) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (StringUtils.isNotEmpty(username)) {
                predicates.add(criteriaBuilder.like(
                        criteriaBuilder.lower(root.get("username")),
                        "%" + username.toLowerCase() + "%"));
            }

            // 收件人是逗号串,只能按包含查
            if (StringUtils.isNotEmpty(toAddresses)) {
                predicates.add(criteriaBuilder.like(
                        criteriaBuilder.lower(root.get("toAddresses")),
                        "%" + toAddresses.toLowerCase() + "%"));
            }

            if (StringUtils.isNotEmpty(subject)) {
                predicates.add(criteriaBuilder.like(
                        criteriaBuilder.lower(root.get("subject")),
                        "%" + subject.toLowerCase() + "%"));
            }

            if (status != null) {
                predicates.add(criteriaBuilder.equal(
                        root.get("status"),
                        status));
            }

            return criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }
}
