package com.example.raisetimeline.common.dto;

import java.util.List;

/** 一覧 API の共通レスポンス（docs/05_api.md 1.3）。nextCursor が null なら最後のページ。 */
public record PageResponse<T>(List<T> items, String nextCursor) {}
