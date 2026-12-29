package com.practice.springbootserver;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class ConnectionSmokeTest {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private RedisConnectionFactory redisConnectionFactory;

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @Test
    void mysqlConnection() throws Exception {
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT 1")) {
            assertTrue(rs.next());
            assertEquals(1, rs.getInt(1));
            System.out.println("MySQL OK: " + conn.getMetaData().getURL());
        }
    }

    @Test
    void redisConnection() {
        try (RedisConnection conn = redisConnectionFactory.getConnection()) {
            assertEquals("PONG", conn.ping());
            String key = "conn:smoke:" + UUID.randomUUID();
            stringRedisTemplate.opsForValue().set(key, "ok", Duration.ofSeconds(10));
            assertEquals("ok", stringRedisTemplate.opsForValue().get(key));
            stringRedisTemplate.delete(key);
            System.out.println("Redis OK: PONG + set/get");
        }
    }
}
