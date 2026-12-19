package com.example.raisetimeline.common.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** 一覧 API の共通レスポンス（docs/05_api.md 1.3）。nextCursor が null なら最後のページ。 */
public record PageResponse<T>(
    List<T> items,
    @Schema(description = "次のページを取得するときに cursor に送る値。null なら最後のページ。中身は解釈しない", nullable = true)
        String nextCursor) {}
