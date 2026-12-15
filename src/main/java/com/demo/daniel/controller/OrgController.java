package com.demo.daniel.controller;

import com.demo.daniel.annotation.OperateLog;
import com.demo.daniel.model.ApiResponse;
import com.demo.daniel.model.dto.OrgUpsertDTO;
import com.demo.daniel.model.entity.LogOperateType;
import com.demo.daniel.model.vo.OrgVO;
import com.demo.daniel.service.OrgService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "机构管理", description = "机构的树形增删改查")
@RestController
@RequestMapping("/api/org")
public class OrgController {

    @Autowired
    private OrgService orgService;

    @Operation(summary = "查询机构树")
    @GetMapping("/tree")
    public ApiResponse<List<OrgVO>> getOrgTree() {
        return ApiResponse.ok(orgService.getOrgTree());
    }

    @Operation(summary = "查询单个机构")
    @GetMapping("/{id}")
    public ApiResponse<OrgVO> getOrg(@PathVariable Long id) {
        return ApiResponse.ok(orgService.getOrg(id));
    }

    @Operation(summary = "新增机构")
    @PostMapping
    @PreAuthorize("hasAuthority('org:add')")
    @OperateLog(module = "机构管理", name = "新增机构", type = LogOperateType.ADD)
    public ApiResponse<Void> addOrg(@RequestBody OrgUpsertDTO request) {
        orgService.upsertOrg(request);
        return ApiResponse.ok();
    }

    @Operation(summary = "编辑机构")
    @PutMapping
    @PreAuthorize("hasAuthority('org:edit')")
    @OperateLog(module = "机构管理", name = "编辑机构", type = LogOperateType.EDIT)
    public ApiResponse<Void> updateOrg(@RequestBody OrgUpsertDTO request) {
        orgService.upsertOrg(request);
        return ApiResponse.ok();
    }

    @Operation(summary = "删除机构")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('org:delete')")
    @OperateLog(module = "机构管理", name = "删除机构", type = LogOperateType.DELETE)
    public ApiResponse<Void> deleteOrg(@PathVariable Long id) {
        orgService.deleteOrg(id);
        return ApiResponse.ok();
    }
}
