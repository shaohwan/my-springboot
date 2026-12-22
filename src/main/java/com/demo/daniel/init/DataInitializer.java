package com.demo.daniel.init;

import com.demo.daniel.model.entity.Permission;
import com.demo.daniel.model.entity.PermissionType;
import com.demo.daniel.model.entity.Role;
import com.demo.daniel.model.entity.User;
import com.demo.daniel.repository.PermissionRepository;
import com.demo.daniel.repository.RoleRepository;
import com.demo.daniel.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Component
@Profile({"dev"})
@Slf4j
public class DataInitializer implements CommandLineRunner {

    private static final Map<String, String> BUTTON_NAMES = Map.ofEntries(
            Map.entry("add", "新增"),
            Map.entry("edit", "编辑"),
            Map.entry("delete", "删除"),
            Map.entry("search", "搜索"),
            Map.entry("reset", "重置"),
            Map.entry("export", "导出"),
            Map.entry("view", "查看"),
            Map.entry("run", "执行"),
            Map.entry("change-status", "启停"),
            Map.entry("upload", "上传"),
            Map.entry("download", "下载"),
            Map.entry("all", "查询"),
            Map.entry("send", "发送"),
            Map.entry("force-logout", "强制下线")
    );

    /**
     * 内置首页菜单路径:前端静态路由,菜单固定最前且不可改动
     */
    private static final String HOME_MENU_URL = "overview/index";

    private static final String ROLE_ADMIN = "管理员";
    private static final String ROLE_USER = "普通用户";

    /**
     * 普通用户不授予的顶级分组,整组连同子孙菜单和按钮一起排除
     */
    private static final String ROLE_USER_EXCLUDED_GROUP = "权限管理";

    /**
     * 菜单树声明:加菜单只改这里。启动时按 url / 权限码判重后补全,
     * 已存在的不会重复创建,也不会覆盖手工改过的名称、图标和排序
     */
    private static final List<MenuDef> MENU_TREE = List.of(
            menu("首页", HOME_MENU_URL, "HomeFilled"),
            group("权限管理", "BrushFilled",
                    menu("用户管理", "auth/user/index", "ChatRound", "user", "add", "edit", "delete", "search", "reset", "export"),
                    menu("角色管理", "auth/role/index", "Baseball", "role", "add", "edit", "delete", "search", "reset"),
                    menu("菜单管理", "auth/permission/index", "Burger", "permission", "add", "edit", "delete", "search", "reset"),
                    menu("岗位管理", "auth/position/index", "AddLocation", "post", "add", "edit", "delete", "search", "reset"),
                    menu("机构管理", "auth/org/index", "OfficeBuilding", "org", "add", "edit", "delete")),
            group("系统管理", "ForkSpoon",
                    menu("定时任务", "tool/job/index", "Present", "job", "add", "edit", "delete", "search", "reset", "run", "change-status"),
                    menu("任务日志", "tool/job/log/index", "UserFilled", "job:log", "search", "view"),
                    menu("文件管理", "tool/attachment/index", "Link", "file", "search", "reset", "upload", "download", "delete"),
                    menu("系统公告", "system/notice/index", "Bell", "notice", "add", "edit", "delete", "search", "reset"),
                    menu("邮件管理", "system/mail/index", "Promotion", "mail", "send", "search", "reset", "view", "delete"),
                    menu("数据图表", "chart/index", "Sunrise")),
            group("日志管理", "CaretBottom",
                    menu("登录日志", "log/login/index", "ChatRound", "log:login", "search", "reset", "export"),
                    menu("操作日志", "log/operate/index", "ChatSquare", "log:operate", "search", "reset", "view")),
            group("应用管理", "GoodsFilled",
                    menu("SQL监控", "monitor/sql/index", "Chicken"),
                    menu("API文档", "tool/swagger/index", "Document"),
                    group("系统监控", "Headset",
                            menu("在线用户", "monitor/online/index", "Avatar", "monitor:online", "all", "force-logout"),
                            menu("服务监控", "monitor/server/index", "BellFilled", "monitor:server", "all"),
                            menu("缓存监控", "monitor/cache/index", "Bicycle", "monitor:cache", "all"))),
            group("AI大模型", "ZoomOut",
                    menu("智能聊天", "ai/index", "Watermelon")));

    // 判重索引:菜单按 url、目录按 父节点+名称、按钮按权限码
    private final Map<String, Permission> menusByUrl = new HashMap<>();
    private final Map<String, Permission> groupsByKey = new HashMap<>();
    private final Map<String, Permission> buttonsByCode = new HashMap<>();
    @Autowired
    private PermissionRepository permissionRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    private int createdCount;

    private static MenuDef group(String name, String icon, MenuDef... children) {
        return new MenuDef(name, null, icon, List.of(), List.of(children));
    }

    private static MenuDef menu(String name, String url, String icon) {
        return new MenuDef(name, url, icon, List.of(), List.of());
    }

    private static MenuDef menu(String name, String url, String icon, String codePrefix, String... actions) {
        List<ButtonDef> buttons = Arrays.stream(actions)
                .map(action -> new ButtonDef(BUTTON_NAMES.getOrDefault(action, action), codePrefix + ":" + action))
                .toList();
        return new MenuDef(name, url, icon, buttons, List.of());
    }

    @Override
    @Transactional
    public void run(String... args) {
        log.info("同步菜单与初始账号...");
        loadExisting();
        syncMenus(MENU_TREE, null);
        Map<String, Role> roles = syncRoles();
        syncUsers(roles);
        log.info("初始化数据同步完成: 新增权限 {} 条", createdCount);
    }

    private void loadExisting() {
        permissionRepository.findAll().forEach(permission -> {
            if (permission.getType() == PermissionType.BUTTON && permission.getCode() != null) {
                buttonsByCode.put(permission.getCode(), permission);
            } else if (permission.getUrl() != null && !permission.getUrl().isBlank()) {
                menusByUrl.put(permission.getUrl(), permission);
            } else {
                groupsByKey.put(groupKey(permission.getParent(), permission.getName()), permission);
            }
        });
    }

    private void syncMenus(List<MenuDef> defs, Permission parent) {
        for (int i = 0; i < defs.size(); i++) {
            MenuDef def = defs.get(i);
            // 首页用负序固定排在最前,避免与存量菜单的 orderNum 并列
            Permission node = ensureMenu(def, parent, HOME_MENU_URL.equals(def.url()) ? -1 : i);
            syncButtons(node, def.buttons());
            if (!def.children().isEmpty()) {
                syncMenus(def.children(), node);
            }
        }
    }

    private Permission ensureMenu(MenuDef def, Permission parent, int orderNum) {
        boolean isGroup = def.url() == null;
        Permission existing = isGroup
                ? groupsByKey.get(groupKey(parent, def.name()))
                : menusByUrl.get(def.url());
        if (existing != null) {
            return existing;
        }
        Permission created = createPermission(def.name(), PermissionType.MENU, def.url(), def.icon(), orderNum, parent);
        permissionRepository.save(created);
        createdCount++;
        if (isGroup) {
            groupsByKey.put(groupKey(parent, def.name()), created);
        } else {
            menusByUrl.put(def.url(), created);
        }
        log.info("新增菜单: {}", def.name());
        return created;
    }

    private void syncButtons(Permission menu, List<ButtonDef> buttons) {
        for (int i = 0; i < buttons.size(); i++) {
            ButtonDef def = buttons.get(i);
            if (buttonsByCode.containsKey(def.code())) {
                continue;
            }
            Permission button = createPermission(def.name(), PermissionType.BUTTON, def.code(), null, i, menu);
            permissionRepository.save(button);
            buttonsByCode.put(def.code(), button);
            createdCount++;
        }
    }

    private String groupKey(Permission parent, String name) {
        return (parent == null ? "root" : parent.getId()) + ":" + name;
    }

    private Map<String, Role> syncRoles() {
        List<Permission> allPermissions = permissionRepository.findAll();
        Set<Long> excluded = collectSubtreeIds(allPermissions, ROLE_USER_EXCLUDED_GROUP);
        Map<String, Role> roles = new LinkedHashMap<>();
        roles.put(ROLE_ADMIN, ensureRole(ROLE_ADMIN, ROLE_ADMIN, allPermissions, Set.of()));
        // 普通用户除权限管理整组外全部授予
        roles.put(ROLE_USER, ensureRole(ROLE_USER, ROLE_USER,
                allPermissions.stream().filter(p -> !excluded.contains(p.getId())).toList(), excluded));
        return roles;
    }

    /**
     * 取顶级分组连同其下所有子孙权限的 ID
     */
    private Set<Long> collectSubtreeIds(List<Permission> allPermissions, String rootName) {
        Optional<Permission> root = allPermissions.stream()
                .filter(p -> p.getParent() == null && rootName.equals(p.getName()))
                .findFirst();
        if (root.isEmpty()) {
            return Set.of();
        }
        Map<Long, List<Permission>> childrenByParent = new HashMap<>();
        for (Permission p : allPermissions) {
            Permission parent = p.getParent();
            if (parent != null && parent.getId() != null) {
                childrenByParent.computeIfAbsent(parent.getId(), k -> new ArrayList<>()).add(p);
            }
        }
        Set<Long> ids = new HashSet<>();
        Deque<Long> queue = new ArrayDeque<>();
        queue.add(root.get().getId());
        while (!queue.isEmpty()) {
            Long id = queue.poll();
            if (!ids.add(id)) {
                continue;
            }
            childrenByParent.getOrDefault(id, List.of()).forEach(child -> queue.add(child.getId()));
        }
        return ids;
    }

    private Role ensureRole(String name, String description, List<Permission> permissions, Set<Long> revoked) {
        Role role = roleRepository.findByName(name)
                .orElseGet(() -> createRole(name, description, new HashSet<>()));
        Set<Permission> granted = role.getPermissions();
        // 补齐缺的授权
        granted.addAll(permissions);
        // 收回不该保留的授权,不然角色会越攒越多
        if (!revoked.isEmpty()) {
            for (Permission grantedPermission : List.copyOf(granted)) {
                if (revoked.contains(grantedPermission.getId())) {
                    granted.remove(grantedPermission);
                }
            }
        }
        return roleRepository.save(role);
    }

    private void syncUsers(Map<String, Role> roles) {
        Set<Role> userRoles = Set.of(roles.get(ROLE_USER));
        createUserIfAbsent("daniel", "王达瓦", "123456", Boolean.FALSE, "daniel@qq.com", "13913133777", userRoles);
        createUserIfAbsent("echo", "木木子", "123456", Boolean.FALSE, "66@123.com", "13913133772", userRoles);
        createUserIfAbsent("nick", "妮妮克", "123456", Boolean.FALSE, "888@456.com", "13811457973", userRoles);
        createUserIfAbsent("jack", "吴杰克", "123456", Boolean.FALSE, "99@qq.com", "13133445566", userRoles);
        createUserIfAbsent("admin", "Administrator", "admin", Boolean.TRUE, "admin@qq.com", "13913133666", null);
        attachUserRole(roles.get(ROLE_USER));
    }

    // 存量账号没挂角色会让菜单空掉,统一补个普通用户
    private void attachUserRole(Role role) {
        userRepository.findAll().forEach(user -> {
            if (Boolean.TRUE.equals(user.getSuperAdmin()) || !user.getRoles().isEmpty()) {
                return;
            }
            user.getRoles().add(role);
            userRepository.save(user);
            log.info("补挂角色: {} -> {}", user.getUsername(), role.getName());
        });
    }

    private void createUserIfAbsent(String username, String realName, String password, Boolean superAdmin,
                                    String email, String phone, Set<Role> roles) {
        if (userRepository.findByUsername(username).isPresent()) {
            return;
        }
        userRepository.save(createUser(username, realName, password, superAdmin, email, phone, roles));
        log.info("新增用户: {}", username);
    }

    private Permission createPermission(String name, PermissionType type, String codeOrUrl, String icon,
                                        int orderNum, Permission parent) {
        Permission permission = new Permission();
        permission.setName(name);
        permission.setType(type);
        permission.setIcon(icon);
        permission.setOrderNum(orderNum);
        permission.setParent(parent);
        if (type == PermissionType.MENU) {
            permission.setUrl(codeOrUrl);
        } else {
            permission.setCode(codeOrUrl);
        }
        return permission;
    }

    private Role createRole(String name, String description, Set<Permission> permissions) {
        Role role = new Role();
        role.setName(name);
        role.setDescription(description);
        role.setPermissions(permissions);
        return role;
    }

    private User createUser(String username, String realName, String password, Boolean superAdmin, String email,
                            String phone, Set<Role> roles) {
        User user = new User();
        user.setUsername(username);
        user.setRealName(realName);
        user.setPassword(passwordEncoder.encode(password));
        user.setSuperAdmin(superAdmin);
        user.setEmail(email);
        user.setPhone(phone);
        if (roles != null) {
            user.setRoles(new HashSet<>(roles));
        }
        return user;
    }

    private record ButtonDef(String name, String code) {
    }

    private record MenuDef(String name, String url, String icon, List<ButtonDef> buttons, List<MenuDef> children) {
    }
}
