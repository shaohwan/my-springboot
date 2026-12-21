package com.demo.daniel.service;

import cn.hutool.http.useragent.UserAgent;
import cn.hutool.http.useragent.UserAgentUtil;
import com.demo.daniel.exception.BusinessException;
import com.demo.daniel.model.ErrorCode;
import com.demo.daniel.model.dto.OnlineUserQueryDTO;
import com.demo.daniel.model.entity.User;
import com.demo.daniel.model.entity.UserToken;
import com.demo.daniel.model.vo.OnlineUserVO;
import com.demo.daniel.repository.TokenRepository;
import com.demo.daniel.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
public class OnlineUserService {

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private TokenRepository tokenRepository;
    @Autowired
    private SessionService sessionService;

    /**
     * 一行就是一个会话,同账号开了三个浏览器就是三行
     */
    public Page<OnlineUserVO> getOnlineUsers(OnlineUserQueryDTO request) {
        LocalDateTime now = LocalDateTime.now();
        Page<UserToken> sessions = tokenRepository.findOnlineSessions(now, StringUtils.trimToNull(request.getKeyword()),
                PageRequest.of(request.getPage(), request.getSize(),
                        Sort.by(Sort.Order.desc("loginTime"), Sort.Order.desc("id"))));

        List<Long> userIds = sessions.getContent().stream().map(UserToken::getUserId).distinct().toList();
        Map<Long, User> userById = userIds.isEmpty() ? Map.of() : userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        return sessions.map(session -> toVO(session, userById.get(session.getUserId())));
    }

    private OnlineUserVO toVO(UserToken session, User user) {
        OnlineUserVO vo = new OnlineUserVO();
        vo.setSessionId(session.getSessionId());
        vo.setUserId(session.getUserId());
        vo.setIp(session.getIp());
        vo.setAddress(session.getAddress());
        vo.setLoginTime(session.getLoginTime());
        vo.setUserAgent(session.getUserAgent());
        vo.setTokenExpiry(session.getRefreshTokenExpiry());
        vo.setRemainMinutes(Duration.between(LocalDateTime.now(), session.getRefreshTokenExpiry()).toMinutes());

        if (user == null) {
            // 账号被删了但会话还没到期,行还是要列出来,否则踢不掉
            vo.setUsername("(账号已删除)");
            return vo;
        }
        vo.setUsername(user.getUsername());
        vo.setRealName(user.getRealName());
        vo.setSuperAdmin(user.getSuperAdmin());
        fillUserAgent(vo, session.getUserAgent());
        return vo;
    }

    /**
     * UserAgent 原文太长,列表只展示解析出来的浏览器和系统,解析失败不影响整行
     */
    private void fillUserAgent(OnlineUserVO vo, String userAgent) {
        if (StringUtils.isBlank(userAgent)) {
            return;
        }
        try {
            UserAgent parsed = UserAgentUtil.parse(userAgent);
            vo.setBrowser(parsed.getBrowser() == null ? null : parsed.getBrowser().getName());
            vo.setOs(parsed.getOs() == null ? null : parsed.getOs().getName());
        } catch (Exception e) {
            log.warn("解析 UserAgent 失败: {}", e.getMessage());
        }
    }

    /**
     * 强制下线只关选中的那几个会话,同账号其它端不受影响
     */
    public void forceLogout(List<String> sessionIds, String currentSessionId) {
        LocalDateTime now = LocalDateTime.now();

        sessionIds.forEach(sessionId -> {
            // 把当前这一端踢掉会让正在操作的页面直接失凭,拦住
            if (StringUtils.equals(sessionId, currentSessionId)) {
                throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "不能强制下线当前登录的这台设备");
            }
            UserToken session = tokenRepository.findBySessionId(sessionId)
                    .filter(token -> token.getRefreshTokenExpiry().isAfter(now))
                    .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_ONLINE.getCode(),
                            "Session " + sessionId + " is not online"));

            sessionService.terminate(session);
        });
    }
}
