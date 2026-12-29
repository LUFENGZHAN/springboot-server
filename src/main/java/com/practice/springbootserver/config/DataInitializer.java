package com.practice.springbootserver.config;

import com.practice.springbootserver.entity.SysUser;
import com.practice.springbootserver.repository.SysUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 启动时若不存在默认管理员账号则自动创建，方便首次部署直接登录后台
 */
@Component
public class DataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final SysUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String initUsername;
    private final String initPassword;
    private final String initNickname;

    public DataInitializer(SysUserRepository userRepository,
                           PasswordEncoder passwordEncoder,
                           @Value("${app.init.username:admin}") String initUsername,
                           @Value("${app.init.password:admin123}") String initPassword,
                           @Value("${app.init.nickname:超级管理员}") String initNickname) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.initUsername = initUsername;
        this.initPassword = initPassword;
        this.initNickname = initNickname;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepository.existsByUsername(initUsername)) {
            return;
        }
        SysUser user = new SysUser();
        user.setUsername(initUsername);
        user.setPassword(passwordEncoder.encode(initPassword));
        user.setNickname(initNickname);
        user.setStatus(1);
        userRepository.save(user);
        log.warn("已初始化默认管理员账号: {}，默认密码: {}，请登录后尽快修改密码", initUsername, initPassword);
    }
}
