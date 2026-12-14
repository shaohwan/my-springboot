package com.demo.daniel.service;

import com.demo.daniel.convert.PermissionConvert;
import com.demo.daniel.exception.BusinessException;
import com.demo.daniel.model.ErrorCode;
import com.demo.daniel.model.dto.PermissionUpsertDTO;
import com.demo.daniel.model.entity.Permission;
import com.demo.daniel.model.entity.Role;
import com.demo.daniel.model.entity.User;
import com.demo.daniel.repository.PermissionRepository;
import com.demo.daniel.repository.RoleRepository;
import com.demo.daniel.repository.UserRepository;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class PermissionService {

    /**
     * 内置首页菜单路径,菜单管理里不允许增改删
     */
    private static final String HOME_MENU_URL = "overview/index";

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PermissionRepository permissionRepository;
    @Autowired
    private RoleRepository roleRepository;

    public List<Permission> getMenuTree(String username) {
        List<Permission> allPermissions = permissionRepository.findAll();
        if (StringUtils.isEmpty(username)) {
            return buildMenuTree(allPermissions);
        }

        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_EXIST.getCode(), "User Name " + username + " not found"));
        if (user.getSuperAdmin()) {
            return buildMenuTree(allPermissions);
        }

        // 按 id 去重,多个角色授予同一权限时不会重复
        Set<Long> grantedIds = user.getRoles().stream()
                .flatMap(role -> role.getPermissions().stream())
                .map(Permission::getId)
                .collect(Collectors.toSet());

        // 首页对所有用户可见,与角色授权无关
        return withHomeMenu(buildMenuTree(withGroupAncestors(allPermissions, grantedIds)), allPermissions);
    }

    // 未授权首页时补回根首位,保证菜单树里首页始终存在
    private List<Permission> withHomeMenu(List<Permission> tree, List<Permission> allPermissions) {
        boolean present = tree.stream().anyMatch(p -> HOME_MENU_URL.equals(p.getUrl()));
        if (!present) {
            allPermissions.stream()
                    .filter(p -> HOME_MENU_URL.equals(p.getUrl()))
                    .findFirst()
                    .ifPresent(home -> tree.add(0, home));
        }
        return tree;
    }

    // 补上缺失的纯分组父节点,否则子菜单会因父节点未授权被提升到根级,层级混乱
    private List<Permission> withGroupAncestors(List<Permission> allPermissions, Set<Long> grantedIds) {
        Map<Long, Permission> permissionMap = allPermissions.stream()
                .collect(Collectors.toMap(Permission::getId, p -> p));
        Set<Long> keepIds = new HashSet<>(grantedIds);

        for (Long id : grantedIds) {
            Permission node = permissionMap.get(id);
            Permission parent = node == null ? null : node.getParent();
            while (parent != null && !keepIds.contains(parent.getId())) {
                // 有路径的父节点未授权时不能补,否则前端会生成越权路由
                if (StringUtils.isNotBlank(parent.getUrl())) {
                    break;
                }
                keepIds.add(parent.getId());
                Permission parentNode = permissionMap.get(parent.getId());
                parent = parentNode == null ? null : parentNode.getParent();
            }
        }

        return allPermissions.stream().filter(p -> keepIds.contains(p.getId())).collect(Collectors.toList());
    }

    private List<Permission> buildMenuTree(List<Permission> permissions) {
        Map<Long, Permission> permissionMap = new HashMap<>();
        for (Permission p : permissions) {
            permissionMap.put(p.getId(), p);
            p.setChildren(new ArrayList<>());
        }

        List<Permission> rootMenus = new ArrayList<>();
        for (Permission p : permissions) {
            Permission parent = p.getParent();
            if (parent == null) {
                rootMenus.add(p);
            } else {
                Long parentId = parent.getId();
                if (parentId == null || !permissionMap.containsKey(parentId)) {
                    rootMenus.add(p);
                } else if (!parentId.equals(p.getId())) {
                    Permission parentNode = permissionMap.get(parentId);
                    parentNode.getChildren().add(p);
                }
            }
        }

        rootMenus.sort(Comparator.comparing(Permission::getOrderNum));
        for (Permission root : rootMenus) {
            root.getChildren().sort(Comparator.comparing(Permission::getOrderNum));
        }

        return rootMenus;
    }

    @Transactional
    public void upsertPermission(PermissionUpsertDTO request) {
        // 内置首页不可改动:前端已禁用按钮,这里兜底拦截直接调接口的场景
        if (HOME_MENU_URL.equals(request.getUrl())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "首页为系统内置菜单，不允许修改");
        }
        if (request.getId() != null) {
            permissionRepository.findById(request.getId())
                    .filter(p -> HOME_MENU_URL.equals(p.getUrl()))
                    .ifPresent(p -> {
                        throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "首页为系统内置菜单，不允许修改");
                    });
        }

        // 图标名对应前端 @element-plus/icons-vue 的组件名,只做格式校验,具体可选值由前端图标库决定
        String icon = request.getIcon();
        if (StringUtils.isNotBlank(icon) && !icon.matches("^[A-Za-z][A-Za-z0-9]{0,63}$")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "Invalid icon name: " + icon);
        }

        Permission permission = Optional.ofNullable(request.getId())
                .flatMap(id -> permissionRepository.findById(id))
                .map(r -> PermissionConvert.convertToEntity(request, r))
                .orElseGet(() -> PermissionConvert.convertToEntity(request, null));

        permission.setParent(Optional.ofNullable(request.getParentId())
                .map(parentId -> permissionRepository.findById(parentId)
                        .orElseThrow(() -> new BusinessException(ErrorCode.PERMISSION_NOT_EXIST.getCode(), "Permission ID " + parentId + " not found")))
                .orElse(null));

        permissionRepository.save(permission);
    }

    @Transactional
    public void deletePermission(Long id) {
        permissionRepository.findById(id).ifPresentOrElse(permission -> {
            // 内置首页不可删除
            if (HOME_MENU_URL.equals(permission.getUrl())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "首页为系统内置菜单，不允许删除");
            }
            List<Permission> allPermissions = new ArrayList<>();
            getPermissions(permission, allPermissions);

            List<Permission> associatedPermissions = checkRoleAssociation(allPermissions);
            if (!associatedPermissions.isEmpty()) {
                String associatedNames = associatedPermissions.stream()
                        .map(Permission::getName).distinct()
                        .collect(Collectors.joining(", "));
                throw new BusinessException(ErrorCode.PERMISSION_IN_USE.getCode()
                        , "Permission or its sub-permissions (" + associatedNames + ") are associated with roles and cannot be deleted");
            }

            permissionRepository.delete(permission);
        }, () -> {
            throw new BusinessException(ErrorCode.PERMISSION_NOT_EXIST.getCode(), "Permission ID " + id + " not found");
        });
    }

    private void getPermissions(Permission permission, List<Permission> permissions) {
        permissions.add(permission);
        for (Permission child : permission.getChildren()) {
            getPermissions(child, permissions);
        }
    }

    private List<Permission> checkRoleAssociation(List<Permission> permissions) {
        List<Permission> associatedPermissions = new ArrayList<>();
        Set<Long> permissionIds = permissions.stream()
                .map(Permission::getId)
                .collect(Collectors.toSet());

        List<Role> roles = roleRepository.findAll();
        for (Role role : roles) {
            for (Permission perm : role.getPermissions()) {
                if (permissionIds.contains(perm.getId())) {
                    associatedPermissions.add(perm);
                }
            }
        }
        return associatedPermissions;
    }

    public Permission getPermission(Long id) {
        return permissionRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.PERMISSION_NOT_EXIST.getCode(), "Permission ID " + id + " not found"));
    }
}
