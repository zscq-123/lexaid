package com.lexaid.auth;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lexaid.common.BizException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailAuthService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private final JdbcTemplate jdbc;
    private final UserMapper users;
    private final PasswordEncoder passwords;
    private final JavaMailSender sender;

    @Value("${app.mail.enabled:false}")
    private boolean enabled;
    @Value("${app.mail.from:}")
    private String from;
    @Value("${app.mail.public-base-url:http://localhost:5173}")
    private String baseUrl;

    public void sendVerification(User user) {
        requireEnabled();
        String token = issue(user.getId(), "VERIFY", 24);
        if (token != null) send(user.getEmail(), "LexAid 邮箱验证",
                "请打开以下链接验证 LexAid 邮箱。链接将在 24 小时后失效：\n\n"
                        + link("verify", token) + "\n\n如果不是你注册的账号，请忽略此邮件。");
    }

    public void resendVerification(String email) {
        requireEnabled();
        User user = findByEmail(email);
        if (user != null && user.getEmailVerifiedAt() == null) sendVerification(user);
    }

    @Transactional
    public void verify(String token) {
        requireEnabled();
        long userId = consume(token, "VERIFY");
        User user = users.selectById(userId);
        if (user == null) throw new BizException("验证链接无效或已过期");
        if (user.getEmailVerifiedAt() == null) {
            user.setEmailVerifiedAt(LocalDateTime.now());
            users.updateById(user);
        }
    }

    public void requestReset(String email) {
        requireEnabled();
        User user = findByEmail(email);
        if (user == null || user.getEmailVerifiedAt() == null) return;
        String token = issue(user.getId(), "RESET", 1);
        if (token != null) send(user.getEmail(), "LexAid 重置密码",
                "请打开以下链接设置新的 LexAid 密码。链接将在 1 小时后失效：\n\n"
                        + link("reset", token) + "\n\n如果不是你发起的请求，请忽略此邮件。");
    }

    @Transactional
    public void resetPassword(String token, String password) {
        requireEnabled();
        long userId = consume(token, "RESET");
        User user = users.selectById(userId);
        if (user == null || user.getEmailVerifiedAt() == null) {
            throw new BizException("重置链接无效或已过期");
        }
        user.setPassword(passwords.encode(password));
        users.updateById(user);
        jdbc.update("UPDATE auth_email_token SET consumed_at = NOW() WHERE user_id = ? AND purpose = 'RESET' AND consumed_at IS NULL", userId);
    }

    private User findByEmail(String email) {
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        return users.selectOne(new LambdaQueryWrapper<User>().eq(User::getEmail, normalized));
    }

    private String issue(long userId, String purpose, int hours) {
        List<LocalDateTime> recent = jdbc.query(
                "SELECT created_at FROM auth_email_token WHERE user_id = ? AND purpose = ? ORDER BY created_at DESC LIMIT 1",
                (rs, rowNum) -> rs.getTimestamp(1).toLocalDateTime(), userId, purpose);
        if (!recent.isEmpty() && recent.get(0).isAfter(LocalDateTime.now().minusMinutes(1))) return null;
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        jdbc.update("DELETE FROM auth_email_token WHERE user_id = ? AND purpose = ?", userId, purpose);
        jdbc.update("INSERT INTO auth_email_token (token_hash, user_id, purpose, expires_at) VALUES (?, ?, ?, ?)",
                hash(token), userId, purpose, LocalDateTime.now().plusHours(hours));
        return token;
    }

    private long consume(String token, String purpose) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) {
            throw new BizException("链接无效或已过期");
        }
        String digest = hash(token);
        List<Long> ids = jdbc.query("SELECT user_id FROM auth_email_token WHERE token_hash = ? AND purpose = ? AND consumed_at IS NULL AND expires_at > NOW()",
                (rs, rowNum) -> rs.getLong(1), digest, purpose);
        if (ids.isEmpty()) throw new BizException("链接无效或已过期");
        int changed = jdbc.update("UPDATE auth_email_token SET consumed_at = NOW() WHERE token_hash = ? AND purpose = ? AND consumed_at IS NULL AND expires_at > NOW()",
                digest, purpose);
        if (changed != 1) throw new BizException("链接无效或已过期");
        return ids.get(0);
    }

    private String link(String action, String token) {
        return baseUrl.replaceAll("/+$", "") + "/login?" + action + "=" + token;
    }

    private void send(String recipient, String subject, String body) {
        SimpleMailMessage mail = new SimpleMailMessage();
        mail.setFrom(from);
        mail.setTo(recipient);
        mail.setSubject(subject);
        mail.setText(body);
        try {
            sender.send(mail);
        } catch (MailException e) {
            log.warn("LexAid mail delivery failed: {}", e.toString());
            throw new BizException(503, "邮件发送失败，请稍后重试");
        }
    }

    private void requireEnabled() {
        if (!enabled) throw new BizException(503, "邮件验证尚未启用");
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
