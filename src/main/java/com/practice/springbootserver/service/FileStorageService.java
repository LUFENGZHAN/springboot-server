package com.practice.springbootserver.service;

import com.practice.springbootserver.common.BusinessException;
import com.practice.springbootserver.dto.FileVO;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * 本地文件存储：保存到 ${app.upload.dir}，按 yyyy/MM 分目录，文件名使用 UUID。
 * 数据库中保存相对路径 ${app.upload.url-prefix}/yyyy/MM/uuid.ext（由 WebMvcConfig 做静态资源映射），
 * 对外返回时通过 {@link #toFullUrl(String)} 按当前请求地址补全为完整 URL
 */
@Service
public class FileStorageService {

    private static final DateTimeFormatter MONTH_DIR = DateTimeFormatter.ofPattern("yyyy/MM");

    /** 图片类上传允许的扩展名 */
    public static final Set<String> IMAGE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "gif", "webp", "bmp");
    /** 通用上传允许的扩展名（图片 + 常见文档 + 压缩包），不提供可执行脚本等危险类型 */
    public static final Set<String> COMMON_EXTENSIONS = Set.of(
            "jpg", "jpeg", "png", "gif", "webp", "bmp",
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
            "txt", "csv", "md", "zip", "rar", "7z"
    );

    private static final long MAX_IMAGE_SIZE = 5L * 1024 * 1024;
    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024;

    private final Path root;
    private final String urlPrefix;

    public FileStorageService(@Value("${app.upload.dir:./uploads}") String uploadDir,
                              @Value("${app.upload.url-prefix:/uploads}") String urlPrefix) {
        this.root = Paths.get(uploadDir).toAbsolutePath().normalize();
        this.urlPrefix = normalizePrefix(urlPrefix);
    }

    @PostConstruct
    public void init() {
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new IllegalStateException("无法创建文件上传目录：" + root, e);
        }
    }

    /** 对外访问路径前缀，如 /uploads */
    public String urlPrefix() {
        return urlPrefix;
    }

    /** 上传根目录的目录 URI（以 / 结尾），供静态资源映射使用 */
    public String rootUri() {
        String uri = root.toUri().toString();
        return uri.endsWith("/") ? uri : uri + "/";
    }

    /**
     * 将站内相对地址（如 /uploads/2026/12/xxx.png）补全为完整访问地址（scheme://host[:port]/uploads/...），
     * 由后端统一生成，调用方无需拼接服务地址；已带协议或非相对地址（data:、blob: 等）原样返回；
     * 无请求上下文（如异步线程）时保留相对地址兜底
     */
    public String toFullUrl(String url) {
        if (url == null || url.isBlank()) {
            return url;
        }
        if (url.startsWith("http://") || url.startsWith("https://") || url.startsWith("data:") || url.startsWith("blob:")) {
            return url;
        }
        String relative = url.startsWith("/") ? url : "/" + url;
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return relative;
        }
        String scheme = firstHeader(request, "X-Forwarded-Proto");
        if (scheme == null) {
            scheme = request.getScheme();
        }
        String forwardedHost = firstHeader(request, "X-Forwarded-Host");
        if (forwardedHost != null) {
            String forwardedPort = firstHeader(request, "X-Forwarded-Port");
            if (forwardedPort != null && !forwardedHost.contains(":") && !isDefaultPort(scheme, forwardedPort)) {
                forwardedHost = forwardedHost + ":" + forwardedPort;
            }
            return scheme + "://" + forwardedHost + relative;
        }
        int port = request.getServerPort();
        String portSuffix = isDefaultPort(scheme, String.valueOf(port)) ? "" : ":" + port;
        return scheme + "://" + request.getServerName() + portSuffix + relative;
    }

    /** 上传结果转为对外完整访问地址（FileVO.url 为完整 URL） */
    public FileVO withFullUrl(FileVO file) {
        if (file == null) {
            return null;
        }
        return new FileVO(toFullUrl(file.url()), file.name(), file.size(), file.contentType());
    }

    /** 通用文件上传：单个文件不超过 10MB */
    public FileVO storeFile(MultipartFile file) {
        return store(file, COMMON_EXTENSIONS, MAX_FILE_SIZE, "文件");
    }

    /** 图片上传（头像等）：仅支持常见图片格式，单个文件不超过 5MB */
    public FileVO storeImage(MultipartFile file) {
        String contentType = file == null ? null : file.getContentType();
        if (contentType != null && !contentType.toLowerCase(Locale.ROOT).startsWith("image/")) {
            throw new BusinessException("只支持上传图片文件");
        }
        return store(file, IMAGE_EXTENSIONS, MAX_IMAGE_SIZE, "图片");
    }

    /** 删除本站上传的文件（如更换头像时清理旧头像），非本站上传地址直接忽略 */
    public void deleteByUrl(String url) {
        if (url == null || !url.startsWith(urlPrefix + "/")) {
            return;
        }
        String relative = url.substring(urlPrefix.length() + 1);
        Path target = root.resolve(relative).normalize();
        if (!target.startsWith(root)) {
            return;
        }
        try {
            Files.deleteIfExists(target);
        } catch (IOException ignored) {
            // 清理旧文件失败不影响主流程
        }
    }

    private FileVO store(MultipartFile file, Set<String> allowedExtensions, long maxSize, String label) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("请选择要上传的" + label);
        }
        if (file.getSize() > maxSize) {
            throw new BusinessException(label + "大小不能超过 " + (maxSize / 1024 / 1024) + "MB");
        }
        String originalName = StringUtils.cleanPath(file.getOriginalFilename() == null ? "" : file.getOriginalFilename());
        originalName = Paths.get(originalName).getFileName().toString();
        if (originalName.isEmpty() || ".".equals(originalName) || "..".equals(originalName)) {
            originalName = "file";
        }
        String extension = StringUtils.getFilenameExtension(originalName);
        extension = extension == null ? "" : extension.toLowerCase(Locale.ROOT);
        if (extension.isEmpty() || !allowedExtensions.contains(extension)) {
            throw new BusinessException(label + "格式不支持，仅支持：" + String.join("、", new TreeSet<>(allowedExtensions)));
        }

        String monthDir = LocalDate.now().format(MONTH_DIR);
        String storedName = UUID.randomUUID().toString().replace("-", "") + "." + extension;
        Path dir = root.resolve(monthDir).normalize();
        try {
            Files.createDirectories(dir);
            file.transferTo(dir.resolve(storedName));
            String url = urlPrefix + "/" + monthDir + "/" + storedName;
            return new FileVO(url, originalName, file.getSize(), file.getContentType());
        } catch (IOException e) {
            throw new BusinessException(500, "文件保存失败，请稍后重试");
        }
    }

    private static String normalizePrefix(String prefix) {
        String value = prefix == null || prefix.isBlank() ? "/uploads" : prefix.trim();
        if (!value.startsWith("/")) {
            value = "/" + value;
        }
        while (value.endsWith("/") && value.length() > 1) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }

    private static HttpServletRequest currentRequest() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servletAttributes) {
            return servletAttributes.getRequest();
        }
        return null;
    }

    /** 读取代理转发头（可能含多个逗号分隔值，取第一个） */
    private static String firstHeader(HttpServletRequest request, String name) {
        String value = request.getHeader(name);
        if (value == null || value.isBlank()) {
            return null;
        }
        int comma = value.indexOf(',');
        String first = (comma >= 0 ? value.substring(0, comma) : value).trim();
        return first.isEmpty() ? null : first;
    }

    private static boolean isDefaultPort(String scheme, String port) {
        return ("http".equalsIgnoreCase(scheme) && "80".equals(port))
                || ("https".equalsIgnoreCase(scheme) && "443".equals(port));
    }
}
