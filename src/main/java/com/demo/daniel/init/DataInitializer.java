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
            Map.entry("all", "查询")
    );

    /**
     * 内置首页菜单路径:前端静态路由,菜单固定最前且不可改动
     */
    private static final String HOME_MENU_URL = "overview/index";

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
                    menu("数据图表", "chart/index", "Sunrise")),
            group("日志管理", "CaretBottom",
                    menu("登录日志", "log/login/index", "ChatRound", "log:login", "search", "reset", "export"),
                    menu("操作日志", "log/operate/index", "ChatSquare", "log:operate", "search", "reset", "view")),
            group("应用管理", "GoodsFilled",
                    menu("SQL监控", "monitor/sql/index", "Chicken"),
                    menu("API文档", "tool/swagger/index", "Document"),
                    group("系统监控", "Headset",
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
        Set<Role> roles = syncRoles();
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

    private Set<Role> syncRoles() {
        List<Permission> allPermissions = permissionRepository.findAll();
        Set<Role> roles = new HashSet<>();
        roles.add(ensureRole("管理员", "管理员", allPermissions));
        roles.add(ensureRole("普通用户", "普通用户", allPermissions));
        return roles;
    }

    private Role ensureRole(String name, String description, List<Permission> allPermissions) {
        Role role = roleRepository.findByName(name)
                .orElseGet(() -> createRole(name, description, new HashSet<>()));
        // 只补齐缺的授权,已有的授权不动
        role.getPermissions().addAll(allPermissions);
        return roleRepository.save(role);
    }

    private void syncUsers(Set<Role> roles) {
        createUserIfAbsent("daniel", "Daniel Wang", "123456", Boolean.FALSE, "daniel@qq.com", "13913133777", roles);
        createUserIfAbsent("admin", "admin", "admin", Boolean.TRUE, "admin@qq.com", "13913133666", null);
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
            user.setRoles(roles);
        }
        return user;
    }

    private record ButtonDef(String name, String code) {
    }

    private record MenuDef(String name, String url, String icon, List<ButtonDef> buttons, List<MenuDef> children) {
    }
}
