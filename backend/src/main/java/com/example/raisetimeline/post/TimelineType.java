package com.example.raisetimeline.post;

import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.common.ErrorResponse.FieldErrorDetail;
import java.util.List;

/** タイムラインの種類（F06）。all＝全ユーザの投稿、following＝自分とフォロー中ユーザの投稿。 */
public enum TimelineType {
  ALL,
  FOLLOWING;

  /** クエリパラメータ type の値を読む。all・following 以外は 400 VALIDATION_ERROR。 */
  public static TimelineType parse(String value) {
    return switch (value) {
      case "all" -> ALL;
      case "following" -> FOLLOWING;
      default ->
          throw new ApiException(
              ErrorCode.VALIDATION_ERROR,
              List.of(new FieldErrorDetail("type", "type は all か following を指定してください")));
    };
  }
}
