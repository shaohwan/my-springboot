package com.demo.daniel.service;

import com.demo.daniel.convert.UserConvert;
import com.demo.daniel.exception.BusinessException;
import com.demo.daniel.model.ErrorCode;
import com.demo.daniel.model.dto.*;
import com.demo.daniel.model.entity.Permission;
import com.demo.daniel.model.entity.User;
import com.demo.daniel.model.vo.UserVO;
import com.demo.daniel.repository.*;
import com.demo.daniel.util.AppConstants;
import com.demo.daniel.util.ExcelUtils;
import com.demo.daniel.util.UserSpecifications;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class UserService {

    /**
     * 签名图存 TEXT 列(上限 64KB),留点余量防止写库报错
     */
    private static final int SIGNATURE_MAX_LENGTH = 60 * 1024;

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private PositionRepository positionRepository;
    @Autowired
    private OrgRepository orgRepository;
    @Autowired
    private OrgService orgService;
    @Autowired
    private PermissionRepository permissionRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    public User getUser(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_EXIST.getCode(), "User ID " + id + " not found"));
    }

    public User getProfile(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_EXIST.getCode(), "User Name " + username + " not found"));
    }

    public Page<User> getUsers(UserQueryDTO request) {
        // 选了机构就覆盖该机构及其下级部门的人员
        Collection<Long> orgIds = request.getOrgId() == null
                ? null
                : orgService.getSelfAndDescendantIds(request.getOrgId());
        Specification<User> spec = UserSpecifications.buildSpecification(request.getUsername(), request.getEmail(),
                request.getPhone(), request.getGender(), orgIds);
        return userRepository.findAll(spec, PageRequest.of(request.getPage(), request.getSize()));
    }

    @Transactional
    public void upsertUser(UserUpsertDTO request) {
        User user = Optional.ofNullable(request.getId())
                .flatMap(id -> userRepository.findById(id))
                .map(s -> UserConvert.convertToEntity(request, s, "password"))
                .orElseGet(() -> {
                    User u = UserConvert.convertToEntity(request, null);
                    u.setPassword(passwordEncoder.encode(request.getPassword()));
                    return u;
                });

        user.setRoles(Optional.ofNullable(request.getRoleIds())
                .map(roleIds -> new HashSet<>(roleRepository.findAllById(roleIds)))
                .orElseGet(HashSet::new));

        user.setPositions(Optional.ofNullable(request.getPositionIds())
                .map(positionIds -> new HashSet<>(positionRepository.findAllById(positionIds)))
                .orElseGet(HashSet::new));

        // 所属机构允许清空,传 null 即不归属任何机构
        user.setOrg(Optional.ofNullable(request.getOrgId())
                .map(orgId -> orgRepository.findById(orgId)
                        .orElseThrow(() -> new BusinessException(ErrorCode.ORG_NOT_EXIST.getCode(), "Org ID " + orgId + " not found")))
                .orElse(null));

        userRepository.save(user);
    }

    public void deleteUsers(List<Long> ids) {
        List<String> errors = new ArrayList<>();
        String currentUsername = SecurityContextHolder.getContext().getAuthentication().getName();

        ids.forEach(id -> userRepository.findById(id).ifPresentOrElse(
                user -> {
                    if (currentUsername.equals(user.getUsername()))
                        errors.add("User " + user.getUsername() + " (ID: " + id + ") cannot be deleted as it is the current user");
                    else
                        userRepository.deleteById(id);
                },
                () -> errors.add("User ID " + id + " not found")
        ));

        Optional.of(errors)
                .filter(errs -> !errs.isEmpty())
                .ifPresent(errs -> {
                    throw new BusinessException(ErrorCode.USER_IS_LOGIN.getCode(),
                            "User(s) cannot be deleted: " + String.join("; ", errs));
                });
    }

    public Set<String> getRoles(String username) {
        return userRepository.findByUsername(username).map(user -> {
            Stream<Permission> sp = user.getSuperAdmin() ? permissionRepository.findAll().stream()
                    : user.getRoles().stream().flatMap(role -> role.getPermissions().stream());
            return sp.map(Permission::getCode).filter(StringUtils::isNotEmpty).collect(Collectors.toSet());
        }).orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_EXIST.getCode()
                , "User Name " + username + " not found"));
    }

    public void updatePassword(UpdatePasswordDTO request) {
        String encodeNewPwd = passwordEncoder.encode(request.getNewPassword());

        userRepository.findByUsername(request.getUsername()).ifPresentOrElse(user -> {
            if (!passwordEncoder.matches(request.getOldPassword(), user.getPassword())) {
                throw new BusinessException(ErrorCode.OLD_PASSWORD_INCORRECT.getCode(), ErrorCode.OLD_PASSWORD_INCORRECT.getMessage());
            } else {
                user.setPassword(encodeNewPwd);
                userRepository.save(user);
            }
        }, () -> {
            throw new BusinessException(ErrorCode.USER_NOT_EXIST.getCode(),
                    "User Name " + request.getUsername() + " not found");
        });
    }

    public void updateProfile(UserProfileDTO request) {
        userRepository.findByUsername(request.getUsername()).ifPresentOrElse(user -> {
            user.setRealName(request.getRealName());
            user.setPhone(request.getPhone());
            user.setEmail(request.getEmail());
            user.setGender(request.getGender());
            userRepository.save(user);
        }, () -> {
            throw new BusinessException(ErrorCode.USER_NOT_EXIST.getCode(),
                    "User Name " + request.getUsername() + " not found");
        });
    }

    public void updateSignature(UserSignatureDTO request) {
        String signature = StringUtils.trimToEmpty(request.getSignature());
        if (signature.length() > SIGNATURE_MAX_LENGTH) {
            throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "签名图片过大,请减少笔画后重新保存");
        }

        User user = getProfile(currentUsername());
        // 空串代表清除签名
        user.setSignature(signature.isEmpty() ? null : signature);
        userRepository.save(user);
    }

    public String getSettings() {
        return getProfile(currentUsername()).getSettings();
    }

    @Transactional
    public void updateSettings(String settings) {
        User user = getProfile(currentUsername());
        user.setSettings(settings);
        userRepository.save(user);
    }

    private String currentUsername() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }

    public void exportUsers() {
        List<UserVO> users = userRepository.findAll().stream().map(UserConvert::convertToVO).collect(Collectors.toList());
        ExcelUtils.exportExcel(users, AppConstants.USER_EXCEL, null, UserVO.class);
    }
}
