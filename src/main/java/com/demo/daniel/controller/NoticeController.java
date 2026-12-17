package com.demo.daniel.controller;

import com.demo.daniel.annotation.OperateLog;
import com.demo.daniel.model.ApiResponse;
import com.demo.daniel.model.dto.NoticeMyQueryDTO;
import com.demo.daniel.model.dto.NoticeQueryDTO;
import com.demo.daniel.model.dto.NoticeUpsertDTO;
import com.demo.daniel.model.entity.LogOperateType;
import com.demo.daniel.model.vo.NoticeVO;
import com.demo.daniel.service.NoticeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "系统公告", description = "公告的发布管理与查阅")
@RestController
@RequestMapping("/api/notice")
public class NoticeController {

    @Autowired
    private NoticeService noticeService;

    @Operation(summary = "分页查询公告列表")
    @GetMapping
    @PreAuthorize("hasAuthority('notice:search')")
    public ApiResponse<Page<NoticeVO>> getNotices(@ModelAttribute NoticeQueryDTO request) {
        return ApiResponse.ok(noticeService.getNotices(request));
    }

    @Operation(summary = "查询当前用户可看到的公告")
    @GetMapping("/my")
    public ApiResponse<Page<NoticeVO>> getMyNotices(@ModelAttribute NoticeMyQueryDTO request) {
        return ApiResponse.ok(noticeService.getMyNotices(request));
    }

    @Operation(summary = "查询当前用户的未读公告数")
    @GetMapping("/my/unread-count")
    public ApiResponse<Long> getUnreadCount() {
        return ApiResponse.ok(noticeService.getUnreadCount());
    }

    @Operation(summary = "标记公告已读")
    @PutMapping("/my/read")
    public ApiResponse<Void> markRead(@RequestBody List<Long> ids) {
        noticeService.markRead(ids);
        return ApiResponse.ok();
    }

    @Operation(summary = "全部公告标记已读")
    @PutMapping("/my/read-all")
    public ApiResponse<Void> markAllRead() {
        noticeService.markAllRead();
        return ApiResponse.ok();
    }

    @Operation(summary = "从我的站内消息里删除公告")
    @DeleteMapping("/my")
    public ApiResponse<Void> dismissMyNotices(@RequestBody List<Long> ids) {
        noticeService.dismissMyNotices(ids);
        return ApiResponse.ok();
    }

    @Operation(summary = "查询单个公告")
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('notice:search')")
    public ApiResponse<NoticeVO> getNotice(@PathVariable Long id) {
        return ApiResponse.ok(noticeService.getNotice(id));
    }

    @Operation(summary = "查看我的公告详情并标记已读")
    @GetMapping("/my/{id}")
    public ApiResponse<NoticeVO> getMyNotice(@PathVariable Long id) {
        return ApiResponse.ok(noticeService.getMyNotice(id));
    }

    @Operation(summary = "新增公告")
    @PostMapping
    @PreAuthorize("hasAuthority('notice:add')")
    @OperateLog(module = "系统公告", name = "新增公告", type = LogOperateType.ADD)
    public ApiResponse<Void> createNotice(@RequestBody NoticeUpsertDTO request) {
        noticeService.upsertNotice(request);
        return ApiResponse.ok();
    }

    @Operation(summary = "编辑公告")
    @PutMapping
    @PreAuthorize("hasAuthority('notice:edit')")
    @OperateLog(module = "系统公告", name = "编辑公告", type = LogOperateType.EDIT)
    public ApiResponse<Void> updateNotice(@RequestBody NoticeUpsertDTO request) {
        noticeService.upsertNotice(request);
        return ApiResponse.ok();
    }

    @Operation(summary = "批量删除公告")
    @DeleteMapping
    @PreAuthorize("hasAuthority('notice:delete')")
    @OperateLog(module = "系统公告", name = "删除公告(们)", type = LogOperateType.DELETE)
    public ApiResponse<Void> deleteNotices(@RequestBody List<Long> ids) {
        noticeService.deleteNotices(ids);
        return ApiResponse.ok();
    }
}
