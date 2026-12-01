package com.sslecture.feedback.dto;

import com.sslecture.feedback.CourseFeedback;
import com.sslecture.user.User;
import java.time.Instant;

/** 一則回覆；{@code authorName} 為回覆者的真實姓名或暱稱（沒有時為帳號） */
public record FeedbackView(
    String id, String author, String authorName, String message, Instant createdAt) {

  public static FeedbackView of(CourseFeedback f) {
    User a = f.getAuthor();
    String name =
        a.getRealName() != null && !a.getRealName().isBlank()
            ? a.getRealName()
            : a.getDisplayName() != null && !a.getDisplayName().isBlank()
                ? a.getDisplayName()
                : a.getUsername();
    return new FeedbackView(
        f.getId().toString(), a.getUsername(), name, f.getMessage(), f.getCreatedAt().toInstant());
  }
}
