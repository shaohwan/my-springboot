package com.demo.daniel.controller;

import com.demo.daniel.annotation.OperateLog;
import com.demo.daniel.convert.AttachmentConvert;
import com.demo.daniel.model.ApiResponse;
import com.demo.daniel.model.dto.AttachmentQueryDTO;
import com.demo.daniel.model.entity.Attachment;
import com.demo.daniel.model.entity.LogOperateType;
import com.demo.daniel.model.vo.AttachmentVO;
import com.demo.daniel.service.FileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.InputStreamResource;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Tag(name = "文件管理", description = "附件上传、下载与列表")
@RestController
@RequestMapping("/api/file")
public class FileController {

    @Autowired
    private FileService fileService;

    @Operation(summary = "上传文件")
    @PostMapping("/upload")
    @PreAuthorize("hasAuthority('file:upload')")
    @OperateLog(module = "文件管理", name = "上传文件", type = LogOperateType.ADD)
    public ApiResponse<AttachmentVO> uploadFile(@RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(AttachmentConvert.convertToVO(fileService.uploadFile(file)));
    }

    @Operation(summary = "分页查询附件列表")
    @GetMapping
    // @PreAuthorize("hasAuthority('file:search')")
    public ApiResponse<Page<AttachmentVO>> getFiles(@ModelAttribute AttachmentQueryDTO request) {
        Page<AttachmentVO> attachments = fileService.getFiles(request).map(AttachmentConvert::convertToVO);
        return ApiResponse.ok(attachments);
    }

    @Operation(summary = "下载文件")
    @GetMapping("/download/{id}")
    @PreAuthorize("hasAuthority('file:download')")
    @OperateLog(module = "文件管理", name = "下载文件", type = LogOperateType.OTHER)
    public ResponseEntity<InputStreamResource> downloadFile(@PathVariable Long id) {
        Attachment attachment = fileService.getFile(id);
        String name = attachment.getName();
        InputStreamResource resource = new InputStreamResource(fileService.downloadFile(name));

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(resource);
    }

    @Operation(summary = "批量删除文件")
    @DeleteMapping
    @PreAuthorize("hasAuthority('file:delete')")
    @OperateLog(module = "文件管理", name = "删除文件(们)", type = LogOperateType.DELETE)
    public ApiResponse<Void> deleteFiles(@RequestBody List<Long> ids) {
        fileService.deleteFiles(ids);
        return ApiResponse.ok();
    }
}
