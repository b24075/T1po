package oit.is.t1.t1project.security;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.Authenticator;
import java.net.PasswordAuthentication;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.test.context.NestedTestConfiguration.EnclosingConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityConfigTest {

  /** H2のエラーコード: 権限不足 */
  private static final int H2_NOT_ENOUGH_RIGHTS = 90096;
  /** H2のエラーコード: ユーザー名またはパスワードが誤っている */
  private static final int H2_WRONG_USER_OR_PASSWORD = 28000;

  private static final RequestPostProcessor FROM_OTHER_HOST = request -> {
    request.setRemoteAddr("192.168.0.10");
    return request;
  };

  @Autowired
  private MockMvc mockMvc;

  @Test
  void 未認証のログイン画面にゲーム名とマニュアルリンクが表示される() throws Exception {
    mockMvc.perform(get("/login"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("<h1>Hit &amp; Blow</h1>")))
        .andExpect(content().string(containsString("<h2>ログイン</h2>")))
        .andExpect(content().string(containsString("href=\"/manual.html\"")));
  }

  @Test
  void 未認証でもマニュアルをログイン画面へ転送せず閲覧できる() throws Exception {
    MvcResult result = mockMvc.perform(get("/manual.html"))
        .andExpect(status().isOk())
        .andReturn();

    String body = new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
    assertTrue(body.contains("<h1>ユーザーマニュアル</h1>"));
  }

  @Test
  void 有効なアカウントでログインするとモード選択画面に名前が表示される() throws Exception {
    MvcResult loginResult = mockMvc.perform(formLogin("/login")
        .user("player1")
        .password("password"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/mode"))
        .andReturn();

    MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
    mockMvc.perform(get("/mode").session(session))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("player1")));
  }

  @Test
  void 無効なアカウントではログインに失敗してモード選択画面に遷移しない() throws Exception {
    mockMvc.perform(formLogin("/login")
        .user("unknown")
        .password("wrong-password"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/login?error=true"));

    mockMvc.perform(get("/login?error=true"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("ユーザー名またはパスワードが正しくありません。")));
  }

  @Test
  void 通常プロファイルではH2コンソールを利用できずアプリのログイン画面へ転送される() throws Exception {
    mockMvc.perform(get("/h2-console"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/login"));
  }

  @Nested
  @NestedTestConfiguration(EnclosingConfiguration.OVERRIDE)
  @SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
      properties = "spring.datasource.url=" + ローカルプロファイル.DB_URL + ";DB_CLOSE_DELAY=-1")
  @AutoConfigureMockMvc
  @ActiveProfiles("local")
  class ローカルプロファイル {

    static final String DB_URL = "jdbc:h2:mem:console-local-profile";

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DataSource dataSource;

    @Value("${t1.h2-console.username}")
    private String consoleUsername;

    @Value("${t1.h2-console.password}")
    private String consolePassword;

    @Test
    void 同じ端末から管理者アカウントでH2コンソールのログイン画面を開ける() throws Exception {
      HttpResponse<String> response = openConsole(port, consoleUsername, consolePassword);

      assertEquals(200, response.statusCode());
      assertFalse(response.uri().getPath().equals("/login"));
      assertTrue(response.body().contains("H2 Console"));
    }

    @Test
    void 管理者アカウントで認証しないとH2コンソールを開けない() throws Exception {
      mockMvc.perform(get("/h2-console/"))
          .andExpect(status().isUnauthorized());
      mockMvc.perform(get("/h2-console/").with(httpBasic(consoleUsername, "wrong-password")))
          .andExpect(status().isUnauthorized());
      mockMvc.perform(get("/h2-console/").with(httpBasic("player1", "password")))
          .andExpect(status().isUnauthorized());
    }

    @Test
    void 外部端末からは管理者アカウントでもH2コンソールを利用できない() throws Exception {
      mockMvc.perform(get("/h2-console/")
          .with(httpBasic(consoleUsername, consolePassword))
          .with(FROM_OTHER_HOST))
          .andExpect(status().isForbidden());
    }

    @Test
    void Console用DBユーザーで試合データを参照更新削除できる() throws Exception {
      assertConsoleUserCanSelectUpdateDelete(dataSource, DB_URL, consoleUsername, consolePassword);
    }

    @Test
    void 誤ったパスワードやアプリ用DB管理者ではDBに接続できない() {
      assertConnectionRejected(DB_URL, consoleUsername, "wrong-password");
      assertConnectionRejected(DB_URL, "sa", "");
    }
  }

  @Nested
  @NestedTestConfiguration(EnclosingConfiguration.OVERRIDE)
  @SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
      properties = "spring.datasource.url=" + テストサーバープロファイル.DB_URL + ";DB_CLOSE_DELAY=-1")
  @AutoConfigureMockMvc
  @ActiveProfiles("test")
  class テストサーバープロファイル {

    static final String DB_URL = "jdbc:h2:mem:console-test-profile";

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private Environment environment;

    @Value("${t1.h2-console.username}")
    private String consoleUsername;

    @Value("${t1.h2-console.password}")
    private String consolePassword;

    @Test
    void 管理者アカウントでH2コンソールのログイン画面を開ける() throws Exception {
      HttpResponse<String> response = openConsole(port, consoleUsername, consolePassword);

      assertEquals(200, response.statusCode());
      assertTrue(response.body().contains("H2 Console"));
    }

    @Test
    void 外部端末からも管理者アカウントならアクセスを拒否されない() throws Exception {
      MvcResult result = mockMvc.perform(get("/h2-console/")
          .with(httpBasic(consoleUsername, consolePassword))
          .with(FROM_OTHER_HOST))
          .andReturn();

      assertNotEquals(401, result.getResponse().getStatus());
      assertNotEquals(403, result.getResponse().getStatus());
      assertEquals("true", environment.getProperty("spring.h2.console.settings.web-allow-others"));
    }

    @Test
    void 管理者認証情報を持たない利用者はH2コンソールを開けない() throws Exception {
      mockMvc.perform(get("/h2-console/").with(FROM_OTHER_HOST))
          .andExpect(status().isUnauthorized());
      mockMvc.perform(get("/h2-console/")
          .with(httpBasic("player1", "password"))
          .with(FROM_OTHER_HOST))
          .andExpect(status().isUnauthorized());
    }

    @Test
    void Console用DBユーザーで試合データを参照更新削除できる() throws Exception {
      assertConsoleUserCanSelectUpdateDelete(dataSource, DB_URL, consoleUsername, consolePassword);
    }

    @Test
    void 管理者認証情報を持たない利用者はDBに接続できない() {
      assertConnectionRejected(DB_URL, consoleUsername, "wrong-password");
      assertConnectionRejected(DB_URL, "sa", "");
    }
  }

  @Nested
  @NestedTestConfiguration(EnclosingConfiguration.OVERRIDE)
  @SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
      properties = "spring.datasource.url=" + 本番プロファイル.DB_URL + ";DB_CLOSE_DELAY=-1")
  @AutoConfigureMockMvc
  @ActiveProfiles("prod")
  class 本番プロファイル {

    static final String DB_URL = "jdbc:h2:mem:console-prod-profile";

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DataSource dataSource;

    @Value("${t1.h2-console.username}")
    private String consoleUsername;

    @Value("${t1.h2-console.password}")
    private String consolePassword;

    @Test
    void 管理者アカウントでH2コンソールのログイン画面を開ける() throws Exception {
      HttpResponse<String> response = openConsole(port, consoleUsername, consolePassword);

      assertEquals(200, response.statusCode());
      assertTrue(response.body().contains("H2 Console"));
    }

    @Test
    void 管理者認証情報を持たない利用者はH2コンソールを開けない() throws Exception {
      mockMvc.perform(get("/h2-console/").with(FROM_OTHER_HOST))
          .andExpect(status().isUnauthorized());
    }

    @Test
    void Console用DBユーザーはSELECTで試合データを参照できる() throws Exception {
      String matchId = insertMatch(dataSource);

      try (Connection console = DriverManager.getConnection(DB_URL, consoleUsername, consolePassword)) {
        assertEquals("player1", findWinner(console, matchId));
      }
    }

    @Test
    void Console用DBユーザーのUPDATEとDELETEはDBに拒否されデータは変わらない() throws Exception {
      String matchId = insertMatch(dataSource);

      try (Connection console = DriverManager.getConnection(DB_URL, consoleUsername, consolePassword)) {
        SQLException update = assertThrows(SQLException.class, () -> executeUpdate(console,
            "UPDATE matches SET winner = 'player2' WHERE match_id = ?", matchId));
        SQLException delete = assertThrows(SQLException.class, () -> executeUpdate(console,
            "DELETE FROM matches WHERE match_id = ?", matchId));
        assertEquals(H2_NOT_ENOUGH_RIGHTS, update.getErrorCode());
        assertEquals(H2_NOT_ENOUGH_RIGHTS, delete.getErrorCode());
      }

      try (Connection admin = dataSource.getConnection()) {
        assertEquals("player1", findWinner(admin, matchId));
      }
    }
  }

  private static HttpResponse<String> openConsole(int port, String username, String password) throws Exception {
    HttpClient client = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .authenticator(new Authenticator() {
          @Override
          protected PasswordAuthentication getPasswordAuthentication() {
            return new PasswordAuthentication(username, password.toCharArray());
          }
        })
        .build();
    return client.send(
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/h2-console")).build(),
        HttpResponse.BodyHandlers.ofString());
  }

  private static void assertConsoleUserCanSelectUpdateDelete(DataSource dataSource, String dbUrl,
      String username, String password) throws SQLException {
    String matchId = insertMatch(dataSource);

    try (Connection console = DriverManager.getConnection(dbUrl, username, password)) {
      assertEquals("player1", findWinner(console, matchId));
      assertEquals(1, executeUpdate(console,
          "UPDATE matches SET winner = 'player2' WHERE match_id = ?", matchId));
      assertEquals("player2", findWinner(console, matchId));
      assertEquals(1, executeUpdate(console, "DELETE FROM matches WHERE match_id = ?", matchId));
      assertEquals(null, findWinner(console, matchId));
    }
  }

  private static void assertConnectionRejected(String dbUrl, String username, String password) {
    SQLException exception = assertThrows(SQLException.class,
        () -> DriverManager.getConnection(dbUrl, username, password).close());
    assertEquals(H2_WRONG_USER_OR_PASSWORD, exception.getErrorCode());
  }

  /** アプリ用DB管理者の接続で、終了済みの試合を1件登録する。 */
  private static String insertMatch(DataSource dataSource) throws SQLException {
    String matchId = UUID.randomUUID().toString();
    try (Connection admin = dataSource.getConnection();
        PreparedStatement statement = admin.prepareStatement(
            "INSERT INTO matches (match_id, mode, first_player, current_turn, winner, status) "
                + "VALUES (?, 'CPU', 'player1', 'player1', 'player1', 'FINISHED')")) {
      statement.setString(1, matchId);
      statement.executeUpdate();
    }
    return matchId;
  }

  private static String findWinner(Connection connection, String matchId) throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(
        "SELECT winner FROM matches WHERE match_id = ?")) {
      statement.setString(1, matchId);
      try (ResultSet resultSet = statement.executeQuery()) {
        return resultSet.next() ? resultSet.getString(1) : null;
      }
    }
  }

  private static int executeUpdate(Connection connection, String sql, String matchId) throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setString(1, matchId);
      return statement.executeUpdate();
    }
  }
}
