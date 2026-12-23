package com.sslecture.care.dto;

import com.sslecture.user.User;

/**
 * 一位學員的關懷配對：輔導教師、分區牧者的帳號與名字，沒有時為 null。
 *
 * <p>名字要一起給：學員看不到其他人的帳號資料（{@code GET /users}），教師也不一定看得到牧者的。
 */
public record AssignmentView(
    String studentUsername, String teacher, String teacherName, String pastor, String pastorName) {

  public static AssignmentView of(User student, User teacher, User pastor) {
    return new AssignmentView(
        student.getUsername(),
        teacher == null ? null : teacher.getUsername(),
        teacher == null ? null : teacher.nameToShow(),
        pastor == null ? null : pastor.getUsername(),
        pastor == null ? null : pastor.nameToShow());
  }
}
