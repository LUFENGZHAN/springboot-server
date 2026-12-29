package com.practice.springbootserver.dto;

/**
 * 文件上传结果
 *
 * @param url         相对访问地址（如 /uploads/2026/12/xxx.png），拼上服务地址即可访问
 * @param name        原始文件名
 * @param size        文件大小（字节）
 * @param contentType 文件 MIME 类型
 */
public record FileVO(String url, String name, long size, String contentType) {
}
