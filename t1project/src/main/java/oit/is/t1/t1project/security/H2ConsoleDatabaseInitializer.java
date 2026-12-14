package oit.is.t1.t1project.security;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Locale;
import java.util.regex.Pattern;

import javax.sql.DataSource;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * H2 Consoleが有効なプロファイル（local・test・prod）で、Console用のDBユーザーを作成する。
 * Console用DBユーザーはアプリ用DB管理者とは別のユーザーで、DB管理者権限を持たない。
 * {@code t1.h2-console.read-only=true}（prod）の場合はSELECTだけ、それ以外はSELECT・UPDATE・DELETEを許可する。
 */
@Component
@ConditionalOnProperty(name = "spring.h2.console.enabled", havingValue = "true")
public class H2ConsoleDatabaseInitializer implements ApplicationRunner {

  /** SQLに埋め込むため、DBユーザー名は英字で始まる英数字とアンダースコアに限定する。 */
  private static final Pattern USERNAME_PATTERN = Pattern.compile("[A-Za-z][A-Za-z0-9_]*");

  private final DataSource dataSource;
  private final String username;
  private final String password;
  private final boolean readOnly;
  private final String applicationDatabaseUsername;

  public H2ConsoleDatabaseInitializer(DataSource dataSource,
      @Value("${t1.h2-console.username}") String username,
      @Value("${t1.h2-console.password}") String password,
      @Value("${t1.h2-console.read-only}") boolean readOnly,
      @Value("${spring.datasource.username}") String applicationDatabaseUsername) {
    this.dataSource = dataSource;
    this.username = username;
    this.password = password;
    this.readOnly = readOnly;
    this.applicationDatabaseUsername = applicationDatabaseUsername;
  }

  @Override
  public void run(ApplicationArguments args) throws SQLException {
    validate();
    String privileges = readOnly ? "SELECT" : "SELECT, UPDATE, DELETE";
    try (Connection connection = dataSource.getConnection();
        Statement statement = connection.createStatement()) {
      statement.execute("CREATE USER IF NOT EXISTS " + username + " PASSWORD " + quote(password));
      statement.execute("ALTER USER " + username + " SET PASSWORD " + quote(password));
      statement.execute("GRANT " + privileges + " ON SCHEMA PUBLIC TO " + username);
    }
  }

  private void validate() {
    if (username == null || !USERNAME_PATTERN.matcher(username).matches()) {
      throw new IllegalStateException(
          "T1_H2_CONSOLE_USERNAME は英字で始まる英数字とアンダースコアで指定してください。");
    }
    if (password == null || password.isBlank()) {
      throw new IllegalStateException("T1_H2_CONSOLE_PASSWORD を設定してください。");
    }
    if (username.toUpperCase(Locale.ROOT).equals(applicationDatabaseUsername.toUpperCase(Locale.ROOT))) {
      throw new IllegalStateException(
          "T1_H2_CONSOLE_USERNAME には、アプリ用DB管理者（" + applicationDatabaseUsername + "）と異なる名前を指定してください。");
    }
  }

  private static String quote(String value) {
    return "'" + value.replace("'", "''") + "'";
  }
}
