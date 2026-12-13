package com.example.raisetimeline.auth.dto;

/** 認証処理の結果。body はレスポンス本文、refreshToken は Cookie に入れる生のトークン（本文には出さない）。 */
public record AuthResult(AuthResponse body, String refreshToken) {}
