package com.demo.daniel.service;

import com.demo.daniel.model.entity.UserToken;
import com.demo.daniel.properties.JwtProperties;
import com.demo.daniel.repository.TokenRepository;
import com.demo.daniel.util.AppConstants;
import com.demo.daniel.util.RedisUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

/**
 * 会话存活判定与关闭。一次登录一行,退出登录和强制下线都走这里
 */
@Service
public class SessionService {

    @Autowired
    private TokenRepository tokenRepository;
    @Autowired
    private RedisUtils redisUtils;
    @Autowired
    private JwtProperties jwtProperties;

    /**
     * 会话是否还可用。Redis 里只存一份副本,查不到就回数据库,缓存被清也不会让已关掉的会话复活
     */
    public boolean isAlive(String sessionId) {
        if (sessionId == null) {
            // 升级前签发的 token 里没有会话号,只能放到它自己过期
            return true;
        }

        Object cached = redisUtils.get(AppConstants.SESSION_CACHE_PREFIX + sessionId);
        if (cached != null) {
            return Boolean.parseBoolean(String.valueOf(cached));
        }

        boolean alive = tokenRepository.findBySessionId(sessionId)
                .filter(token -> token.getRefreshTokenExpiry().isAfter(LocalDateTime.now()))
                .isPresent();
        // 副本只放 access token 的有效期,下一张 token 用上来时会再回源一次
        redisUtils.setWithExpire(AppConstants.SESSION_CACHE_PREFIX + sessionId, String.valueOf(alive),
                jwtProperties.getExpiration(), TimeUnit.MILLISECONDS);
        return alive;
    }

    /**
     * 关掉一个会话:refresh token 就地过期,再让存活副本失效,下一个请求就被拒
     */
    public void terminate(UserToken token) {
        token.setRefreshTokenExpiry(LocalDateTime.now());
        tokenRepository.save(token);

        if (token.getSessionId() != null) {
            redisUtils.delete(AppConstants.SESSION_CACHE_PREFIX + token.getSessionId());
        }
    }
}
