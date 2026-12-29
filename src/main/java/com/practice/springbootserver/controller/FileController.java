package com.practice.springbootserver.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.practice.springbootserver.common.R;
import com.practice.springbootserver.dto.FileVO;
import com.practice.springbootserver.service.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/files")
@RequiredArgsConstructor
public class FileController {

    private final FileStorageService fileStorageService;

    /**
     * 通用文件上传（需登录且具备 files 权限，与「文件上传」页面权限一致）：multipart/form-data，字段名 file。
     * 支持图片与常见文档/压缩包，单个文件不超过 10MB；返回相对访问地址 url
     */
    @PostMapping("/upload")
    public R<FileVO> upload(@RequestParam("file") MultipartFile file) {
        StpUtil.checkPermission("files");
        return R.ok(fileStorageService.storeFile(file));
    }
}
