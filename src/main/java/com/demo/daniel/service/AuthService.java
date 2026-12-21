package com.demo.daniel.service;

import com.demo.daniel.exception.AuthException;
import com.demo.daniel.exception.BusinessException;
import com.demo.daniel.model.ErrorCode;
import com.demo.daniel.model.dto.LoginRequest;
import com.demo.daniel.model.dto.LogoutRequest;
import com.demo.daniel.model.dto.RefreshRequest;
import com.demo.daniel.model.entity.LogLoginOperation;
import com.demo.daniel.model.entity.LogStatus;
import com.demo.daniel.model.entity.User;
import com.demo.daniel.model.entity.UserToken;
import com.demo.daniel.model.vo.LoginVO;
import com.demo.daniel.model.vo.RefreshVO;
import com.demo.daniel.repository.TokenRepository;
import com.demo.daniel.repository.UserRepository;
import com.demo.daniel.util.AppConstants;
import com.demo.daniel.util.HttpContextUtils;
import com.demo.daniel.util.IpUtils;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class AuthService {

    @Autowired
    private AuthenticationManager authenticationManager;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private TokenRepository tokenRepository;
    @Autowired
    private JwtTokenProvider jwtTokenProvider;
    @Autowired
    private UserService userService;
    @Autowired
    private LogLoginService logLoginService;
    @Autowired
    private SessionService sessionService;

    public LoginVO login(LoginRequest request) {
        userRepository.findByUsername(request.getUsername()).filter(user -> !user.getEnabled()).ifPresent(user -> {
            throw new BusinessException(ErrorCode.USER_DISABLED.getCode(), ErrorCode.USER_DISABLED.getMessage());
        });

        try {
            authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(request.getUsername(), request.getPassword()));
        } catch (BadCredentialsException e) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS.getCode(), ErrorCode.INVALID_CREDENTIALS.getMessage());
        }

        String username = request.getUsername();
        // 一次登录开一个会话,同账号多端各自独立,不再相互挤占 refresh token
        String sessionId = UUID.randomUUID().toString();
        String accessToken = jwtTokenProvider.generateToken(username, userService.getRoles(username), sessionId);
        String refreshToken = UUID.randomUUID().toString();

        LoginVO loginVO = new LoginVO();
        loginVO.setUsername(username);
        loginVO.setAccessToken(accessToken);
        loginVO.setRefreshToken(refreshToken);

        // rememberMe 是可空包装类型,不传时拆箱会 NPE,这里按不记住处理
        LocalDateTime refreshTokenExpiry = LocalDateTime.now().plusDays(Boolean.TRUE.equals(request.getRememberMe())
                ? AppConstants.REFRESH_EXPIRY_REMEMBER : AppConstants.REFRESH_EXPIRY_NOT_REMEMBER);

        createSession(username, sessionId, refreshToken, refreshTokenExpiry);
        return loginVO;
    }

    public void logout(LogoutRequest request) {
        String username = request.getUsername();
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_EXIST.getCode(), "User Name " + username + " not found"));

        // 退出只关当前这一端。拿不到会话号就说明请求头里没有可用 token,保守起见把该账号全关掉
        String sessionId = currentSessionId();
        if (sessionId == null) {
            tokenRepository.findByUserIdAndRefreshTokenExpiryAfter(user.getId(), LocalDateTime.now())
                    .forEach(sessionService::terminate);
        } else {
            tokenRepository.findBySessionId(sessionId).ifPresent(sessionService::terminate);
        }

        logLoginService.saveLog(username, LogStatus.SUCCESS, LogLoginOperation.LOGOUT_SUCCESS);
    }

    public RefreshVO refreshToken(RefreshRequest request) {
        UserToken session = tokenRepository.findByRefreshToken(request.getRefreshToken())
                .filter(token -> !token.getRefreshTokenExpiry().isBefore(LocalDateTime.now()))
                .orElseThrow(() -> new AuthException(ErrorCode.UNAUTHORIZED.getCode(), ErrorCode.UNAUTHORIZED.getMessage()));

        // 会话记录里已经有 userId,身份以它为准,不再信请求体里传来的用户名
        String username = userRepository.findById(session.getUserId())
                .map(User::getUsername)
                .orElseThrow(() -> new AuthException(ErrorCode.UNAUTHORIZED.getCode(), ErrorCode.UNAUTHORIZED.getMessage()));

        RefreshVO refreshVO = new RefreshVO();
        refreshVO.setAccessToken(jwtTokenProvider.generateToken(username, userService.getRoles(username), session.getSessionId()));
        refreshVO.setRefreshToken(request.getRefreshToken());
        return refreshVO;
    }

    public Boolean isTokenExpired(RefreshRequest request) {
        return tokenRepository.findByRefreshToken(request.getRefreshToken())
                .map(UserToken::getRefreshTokenExpiry)
                .filter(expiry -> !expiry.isBefore(LocalDateTime.now()))
                .isEmpty();
    }

    private void createSession(String username, String sessionId, String refreshToken, LocalDateTime refreshTokenExpiry) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_EXIST.getCode(), "User Name " + username + " not found"));

        HttpServletRequest request = HttpContextUtils.getHttpServletRequest();
        String ip = IpUtils.getClientIp(request);

        UserToken token = new UserToken();
        token.setSessionId(sessionId);
        token.setUserId(user.getId());
        token.setRefreshToken(refreshToken);
        token.setRefreshTokenExpiry(refreshTokenExpiry);
        token.setLoginTime(LocalDateTime.now());
        token.setIp(ip);
        token.setAddress(IpUtils.getLocationByIp(ip));
        token.setUserAgent(StringUtils.left(IpUtils.getUserAgent(request), AppConstants.USER_AGENT_LENGTH_LIMIT));
        tokenRepository.save(token);

        // 顺手清掉这个账号已过期的会话,否则表只增不减
        tokenRepository.deleteByUserIdAndRefreshTokenExpiryBefore(user.getId(), token.getLoginTime());
    }

    private String currentSessionId() {
        try {
            Object sessionId = HttpContextUtils.getHttpServletRequest().getAttribute(AppConstants.SESSION_ID_ATTR);
            return sessionId instanceof String value ? value : null;
        } catch (IllegalStateException e) {
            return null;
        }
    }
}
