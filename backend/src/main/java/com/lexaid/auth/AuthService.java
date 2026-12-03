package com.lexaid.auth;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lexaid.auth.dto.LoginRequest;
import com.lexaid.auth.dto.LoginResponse;
import com.lexaid.auth.dto.ProfileUpdateRequest;
import com.lexaid.auth.dto.RegisterRequest;
import com.lexaid.auth.dto.UserVO;
import com.lexaid.common.BizException;
import com.lexaid.common.JwtUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * 认证服务：注册、登录、当前用户
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final AvatarService avatars;
    private final UserProfileService profiles;
    private final EmailAuthService emailAuth;

    @Value("${app.mail.enabled:false}")
    private boolean mailEnabled;

    /**
     * 注册：用户名唯一，密码 BCrypt 加密
     */
    public UserVO register(RegisterRequest req) {
        String email = req.getEmail() == null ? "" : req.getEmail().trim().toLowerCase(java.util.Locale.ROOT);
        if (mailEnabled && email.isBlank()) {
            throw new BizException("请输入邮箱地址");
        }
        Long count = userMapper.selectCount(
                new LambdaQueryWrapper<User>().eq(User::getUsername, req.getUsername()));
        if (count != null && count > 0) {
            throw new BizException("用户名已存在");
        }
        if (!email.isBlank()) {
            Long emailCount = userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getEmail, email));
            if (emailCount != null && emailCount > 0) throw new BizException("邮箱已被使用");
        }
        User user = new User();
        user.setUsername(req.getUsername());
        user.setPassword(passwordEncoder.encode(req.getPassword()));
        user.setEmail(email.isBlank() ? null : email);
        if (!mailEnabled) user.setEmailVerifiedAt(java.time.LocalDateTime.now());
        user.setNickname(req.getNickname() == null || req.getNickname().isBlank()
                ? req.getUsername() : req.getNickname());
        user.setRole("USER");
        userMapper.insert(user);
        if (mailEnabled) {
            try {
                emailAuth.sendVerification(user);
            } catch (BizException e) {
                throw new BizException(503, "账号已创建，但验证邮件发送失败；请在登录页重发验证邮件");
            }
        }
        return view(user, null);
    }

    /**
     * 登录：校验密码并签发 JWT
     */
    public LoginResponse login(LoginRequest req) {
        User user = userMapper.selectOne(
                new LambdaQueryWrapper<User>().eq(User::getUsername, req.getUsername()));
        if (user == null || !passwordEncoder.matches(req.getPassword(), user.getPassword())) {
            throw new BizException("用户名或密码错误");
        }
        if (mailEnabled && user.getEmail() != null && user.getEmailVerifiedAt() == null) {
            throw new BizException(403, "请先验证邮箱");
        }
        String token = jwtUtil.generate(user.getId(), user.getUsername(), user.getRole());
        return new LoginResponse(token, view(user, avatars.version(user.getId())));
    }

    /**
     * 当前用户信息（基于 token 中的 userId 查询最新数据）
     */
    public UserVO me(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(401, "用户不存在");
        }
        return view(user, avatars.version(userId));
    }

    @Transactional
    public UserVO updateProfile(long userId, ProfileUpdateRequest request) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(401, "用户不存在");
        }
        user.setNickname(request.getNickname().trim());
        userMapper.updateById(user);
        profiles.save(userId, request);
        return view(user, avatars.version(userId));
    }

    @Transactional
    public UserVO replaceAvatar(long userId, MultipartFile upload) {
        avatars.replace(userId, upload);
        return me(userId);
    }

    @Transactional
    public UserVO removeAvatar(long userId) {
        avatars.remove(userId);
        return me(userId);
    }

    private UserVO view(User user, String avatarVersion) {
        var profile = profiles.get(user.getId());
        return new UserVO(user.getId(), user.getUsername(), user.getNickname(), user.getRole(), avatarVersion,
                profile.gender(), profile.phone(), profile.examGoal(), profile.legalExamAttempts(),
                profile.masterExamAttempts(), profile.legalExamYear(), profile.masterExamYear(),
                profile.legalExamStage(), profile.masterExamStage(), profile.preparationStatus(),
                user.getEmail(), user.getEmailVerifiedAt() != null);
    }
}
