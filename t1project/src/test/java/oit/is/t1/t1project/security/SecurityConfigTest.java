package oit.is.t1.t1project.security;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.test.context.NestedTestConfiguration.EnclosingConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityConfigTest {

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
  @SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
  @AutoConfigureMockMvc
  @ActiveProfiles("local")
  class ローカルプロファイル {

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void 同じ端末からはアプリにログインせずH2コンソールのログイン画面を開ける() throws Exception {
      HttpClient client = HttpClient.newBuilder()
          .followRedirects(HttpClient.Redirect.NORMAL)
          .build();
      HttpResponse<String> response = client.send(
          HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/h2-console")).build(),
          HttpResponse.BodyHandlers.ofString());

      assertEquals(200, response.statusCode());
      assertFalse(response.uri().getPath().equals("/login"));
      assertTrue(response.body().contains("H2 Console"));
    }

    @Test
    void 外部端末からはH2コンソールを利用できない() throws Exception {
      mockMvc.perform(get("/h2-console").with(request -> {
        request.setRemoteAddr("192.168.0.10");
        return request;
      }))
          .andExpect(status().isForbidden());
    }
  }
}
