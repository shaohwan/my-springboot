package com.demo.daniel.repository;

import com.demo.daniel.model.entity.UserToken;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface TokenRepository extends JpaRepository<UserToken, Long> {

    Optional<UserToken> findBySessionId(String sessionId);

    /**
     * refresh token 是随机 UUID,凭它就能定位到具体哪一端
     */
    Optional<UserToken> findByRefreshToken(String refreshToken);

    List<UserToken> findByUserIdAndRefreshTokenExpiryAfter(Long userId, LocalDateTime now);

    /**
     * 派生删除要先查再逐条 remove,没有事务会抛 TransactionRequiredException,登录又不想被它带崩,所以自带事务
     */
    @Transactional
    long deleteByUserIdAndRefreshTokenExpiryBefore(Long userId, LocalDateTime now);

    /**
     * 在线 = 会话还没到期。退出登录和强制下线都会把到期时间改成当前时刻
     */
    @Query("""
            select t from UserToken t, User u
            where t.userId = u.id and t.refreshTokenExpiry > :now
            and (:keyword is null
                 or lower(u.username) like concat('%', lower(:keyword), '%')
                 or lower(u.realName) like concat('%', lower(:keyword), '%'))
            """)
    Page<UserToken> findOnlineSessions(@Param("now") LocalDateTime now, @Param("keyword") String keyword, Pageable pageable);
}
