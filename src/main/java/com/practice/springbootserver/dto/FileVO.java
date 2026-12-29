package com.practice.springbootserver.dto;

/**
 * 文件上传结果
 *
 * @param url         完整访问地址（如 http://host:port/uploads/2026/12/xxx.png），可直接访问，无需前端拼接服务地址
 * @param name        原始文件名
 * @param size        文件大小（字节）
 * @param contentType 文件 MIME 类型
 */
public record FileVO(String url, String name, long size, String contentType) {
}
