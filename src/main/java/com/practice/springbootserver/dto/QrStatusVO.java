package com.practice.springbootserver.dto;

/**
 * 扫码登录状态：WAITING（待扫码）/ SCANNED（已扫描，待 App 确认）/ CONFIRMED（已确认，携带登录凭证）
 * / CANCELED（App 已取消）/ EXPIRED（二维码已过期）
 */
public record QrStatusVO(String status, String tokenName, String tokenValue, Long expiresIn, UserInfoVO user) {

    public static QrStatusVO of(String status) {
        return new QrStatusVO(status, null, null, null, null);
    }

    public static QrStatusVO confirmed(String tokenName, String tokenValue, long expiresIn, UserInfoVO user) {
        return new QrStatusVO("CONFIRMED", tokenName, tokenValue, expiresIn, user);
    }
}
