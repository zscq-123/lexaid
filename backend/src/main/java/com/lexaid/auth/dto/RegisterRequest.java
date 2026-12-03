package com.lexaid.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 注册请求
 */
@Data
public class RegisterRequest {

    @NotBlank(message = "用户名不能为空")
    @Size(min = 2, max = 50, message = "用户名长度需在 2~50 之间")
    private String username;

    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 50, message = "密码长度需在 6~50 之间")
    private String password;

    @Email(message = "邮箱格式不正确")
    @Size(max = 254, message = "邮箱最长 254 个字符")
    private String email;

    @Size(max = 50, message = "昵称最长 50 个字符")
    private String nickname;
}
