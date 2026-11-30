package com.sslecture.auth.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sslecture.common.api.BusinessException;
import com.sslecture.user.UserRepository;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 換發與登出同時發生：換發讀到工作階段之後，登出（或撤銷全部登入）才完成。換發不能把撤銷蓋回去。
 *
 * <p>以前換發經由實體順延期限，Hibernate 的 UPDATE 寫回所有欄位，連同讀取當時的 {@code is_revoked = false}， 登出因此失效（前端 e2e
 * 的「登出後舊的 Refresh Token 不能再用」偶爾失敗）。
 */
@SpringBootTest
@ActiveProfiles("test")
class SessionRaceTests {

  @Autowired SessionService sessions;
  @Autowired RefreshTokenRepository repository;
  @Autowired UserRepository users;
  @Autowired TransactionTemplate transactions;
  @Autowired JdbcTemplate jdbc;

  @Test
  void aSignOutThatFinishesWhileARefreshIsUnderwayStays() {
    SessionService.Started started =
        transactions.execute(
            tx -> sessions.start(users.findByUsername("student").orElseThrow(), false));
    String token = started.refreshToken();
    var id = started.session().getId();

    assertThatThrownBy(() ->
            transactions.executeWithoutResult(tx -> {
              // The refresh has read the session (not revoked yet) ...
              repository.findById(id).orElseThrow();
              // ... then the sign-out commits in another transaction ...
              CompletableFuture.runAsync(
                      () -> transactions.executeWithoutResult(t -> sessions.revoke(id)))
                  .join();
              // ... and the refresh carries on with what it read
              sessions.use(token);
            }))
        .isInstanceOf(BusinessException.class);

    Boolean revoked =
        jdbc.queryForObject(
            "SELECT is_revoked FROM refresh_tokens WHERE id = ?", Boolean.class, id.toString());
    assertThat(revoked).isTrue();
    assertThatThrownBy(() -> sessions.use(token)).isInstanceOf(BusinessException.class);
  }
}
