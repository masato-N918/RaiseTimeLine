package com.example.raisetimeline.image;

/**
 * 検証とメタデータの削除が済んだ画像。
 *
 * @param data 保存するバイト列
 * @param format 形式
 * @param width 表示上の幅（px、向きの補正後）
 * @param height 表示上の高さ（px、向きの補正後）
 */
public record ProcessedImage(byte[] data, ImageFormat format, int width, int height) {}
