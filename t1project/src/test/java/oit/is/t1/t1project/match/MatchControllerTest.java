package oit.is.t1.t1project.match;

import java.nio.charset.StandardCharsets;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class MatchControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @Test
  void モード選択に人対人と人対CPUの開始ボタンがある() throws Exception {
    MockHttpSession session = loginAs("player1");

    mockMvc.perform(get("/mode").session(session))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("/matches/human")))
        .andExpect(content().string(containsString("/matches/cpu")))
        .andExpect(content().string(containsString("プライベートマッチを作成")))
        .andExpect(content().string(containsString("/matches/private/join")));
  }

  @Test
  void モード選択から同じタブでユーザーマニュアルを開ける() throws Exception {
    MockHttpSession session = loginAs("player1");

    mockMvc.perform(get("/mode").session(session))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("href=\"/manual.html\"")))
        .andExpect(content().string(containsString("ユーザーマニュアル")))
        .andExpect(content().string(org.hamcrest.Matchers.not(containsString("target=\"_blank\""))));

    MvcResult manualResult = mockMvc.perform(get("/manual.html").session(session))
        .andExpect(status().isOk())
        .andReturn();
    String manualHtml = new String(manualResult.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
    org.junit.jupiter.api.Assertions.assertTrue(manualHtml.contains("<h1>ユーザーマニュアル</h1>"));
  }

  @Test
  void 人対人を選ぶと試合ID付きの対戦画面へ遷移する() throws Exception {
    MockHttpSession session = loginAs("player1");

    MvcResult result = mockMvc.perform(post("/matches/human").with(csrf()).session(session))
        .andExpect(status().is3xxRedirection())
        .andReturn();
    String location = result.getResponse().getRedirectedUrl();

    org.junit.jupiter.api.Assertions.assertTrue(location.matches("/game\\?matchId=[a-f0-9-]+"));
    mockMvc.perform(get(location).session(session))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("試合ID:")));
  }

  @Test
  void 人対CPUを選ぶと待機画面を経ずに対戦画面へ遷移する() throws Exception {
    MockHttpSession session = loginAs("player2");

    MvcResult result = mockMvc.perform(post("/matches/cpu").with(csrf()).session(session))
        .andExpect(status().is3xxRedirection())
        .andReturn();
    String location = result.getResponse().getRedirectedUrl();

    org.junit.jupiter.api.Assertions.assertTrue(location.matches("/game\\?matchId=[a-f0-9-]+"));
    mockMvc.perform(get(location).session(session))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("対戦")))
        .andExpect(content().string(notContains("対戦相手を待っています。")));
  }

  @Test
  void プライベートマッチを作成再発行キャンセルできる() throws Exception {
    MockHttpSession session = loginAs("player1");
    MvcResult created = mockMvc.perform(post("/matches/private").with(csrf()).session(session))
        .andExpect(status().is3xxRedirection())
        .andReturn();
    String location = created.getResponse().getRedirectedUrl();
    org.junit.jupiter.api.Assertions.assertTrue(location.matches("/matches/private\\?matchId=[a-f0-9-]+"));

    MvcResult privatePage = mockMvc.perform(get(location).session(session))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("IDを再発行")))
        .andExpect(content().string(containsString("試合をキャンセル")))
        .andReturn();
    String page = privatePage.getResponse().getContentAsString(StandardCharsets.UTF_8);
    java.util.regex.Matcher codeMatch = java.util.regex.Pattern.compile("<strong>(\\d{6})</strong>").matcher(page);
    org.junit.jupiter.api.Assertions.assertTrue(codeMatch.find());
    String oldCode = codeMatch.group(1);

    MvcResult reissued = mockMvc.perform(post("/matches/private/reissue")
        .param("matchId", location.substring(location.indexOf('=') + 1))
        .with(csrf()).session(session))
        .andExpect(status().is3xxRedirection())
        .andReturn();
    MvcResult newPage = mockMvc.perform(get(reissued.getResponse().getRedirectedUrl()).session(session))
        .andExpect(status().isOk())
        .andReturn();
    org.junit.jupiter.api.Assertions.assertFalse(
        newPage.getResponse().getContentAsString(StandardCharsets.UTF_8).contains("<strong>" + oldCode + "</strong>"));

    mockMvc.perform(post("/matches/private/cancel")
        .param("matchId", location.substring(location.indexOf('=') + 1))
        .with(csrf()).session(session))
        .andExpect(status().is3xxRedirection())
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl("/mode"));
  }

      @Test
      void 有効コードで参加すると両者の画面と作成者の状態確認が同じ試合になる() throws Exception {
      MockHttpSession ownerSession = loginAs("player1");
      MockHttpSession guestSession = loginAs("player2");
      MvcResult created = mockMvc.perform(post("/matches/private").with(csrf()).session(ownerSession))
        .andExpect(status().is3xxRedirection())
        .andReturn();
      String privateUrl = created.getResponse().getRedirectedUrl();
      String matchId = privateUrl.substring(privateUrl.indexOf('=') + 1);
      MvcResult waitingPage = mockMvc.perform(get(privateUrl).session(ownerSession))
        .andExpect(status().isOk())
        .andReturn();
      java.util.regex.Matcher codeMatch = java.util.regex.Pattern.compile("<strong>(\\d{6})</strong>")
        .matcher(waitingPage.getResponse().getContentAsString(StandardCharsets.UTF_8));
      org.junit.jupiter.api.Assertions.assertTrue(codeMatch.find());
      String code = codeMatch.group(1);

      mockMvc.perform(get("/matches/private/join").session(guestSession))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("6桁の参加コード")));
      MvcResult joined = mockMvc.perform(post("/matches/private/join")
        .with(csrf()).session(guestSession).param("participationCode", code))
        .andExpect(status().is3xxRedirection())
        .andReturn();
      org.junit.jupiter.api.Assertions.assertEquals("/game?matchId=" + matchId,
        joined.getResponse().getRedirectedUrl());

      mockMvc.perform(get("/matches/private/status")
        .session(ownerSession).param("matchId", matchId))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("\"joined\":true")))
        .andExpect(content().string(containsString("/game?matchId=" + matchId)));
      mockMvc.perform(get("/game").session(ownerSession).param("matchId", matchId))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("試合ID:")));
      mockMvc.perform(get(joined.getResponse().getRedirectedUrl()).session(guestSession))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("試合ID:")));

      mockMvc.perform(post("/matches/private/join")
        .with(csrf()).session(guestSession).param("participationCode", code))
        .andExpect(status().is3xxRedirection())
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
          .redirectedUrl("/matches/private/join?error=true"));
      }

      @Test
      void 存在しないコードとキャンセル済みコードは同じ画面エラーになる() throws Exception {
      MockHttpSession ownerSession = loginAs("player1");
      MockHttpSession guestSession = loginAs("player2");

      MvcResult invalid = mockMvc.perform(post("/matches/private/join")
        .with(csrf()).session(guestSession).param("participationCode", "999999"))
        .andExpect(status().is3xxRedirection())
        .andReturn();
      String invalidPage = mockMvc.perform(get(invalid.getResponse().getRedirectedUrl()).session(guestSession))
        .andExpect(status().isOk())
        .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
      org.junit.jupiter.api.Assertions.assertTrue(invalidPage.contains("参加コードが無効か、すでに使用されています。"));

      MvcResult created = mockMvc.perform(post("/matches/private").with(csrf()).session(ownerSession))
        .andReturn();
      String privateUrl = created.getResponse().getRedirectedUrl();
      String matchId = privateUrl.substring(privateUrl.indexOf('=') + 1);
      MvcResult waitingPage = mockMvc.perform(get(privateUrl).session(ownerSession)).andReturn();
      java.util.regex.Matcher codeMatch = java.util.regex.Pattern.compile("<strong>(\\d{6})</strong>")
        .matcher(waitingPage.getResponse().getContentAsString(StandardCharsets.UTF_8));
      org.junit.jupiter.api.Assertions.assertTrue(codeMatch.find());
      String cancelledCode = codeMatch.group(1);
      mockMvc.perform(post("/matches/private/cancel")
        .with(csrf()).session(ownerSession).param("matchId", matchId))
        .andExpect(status().is3xxRedirection());

      MvcResult cancelled = mockMvc.perform(post("/matches/private/join")
        .with(csrf()).session(guestSession).param("participationCode", cancelledCode))
        .andExpect(status().is3xxRedirection())
        .andReturn();
      String cancelledPage = mockMvc.perform(get(cancelled.getResponse().getRedirectedUrl()).session(guestSession))
        .andExpect(status().isOk())
        .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
      org.junit.jupiter.api.Assertions.assertTrue(cancelledPage.contains("参加コードが無効か、すでに使用されています。"));
      org.junit.jupiter.api.Assertions.assertEquals(
        invalidPage.substring(invalidPage.indexOf("role=\"alert\""), invalidPage.indexOf("</p>", invalidPage.indexOf("role=\"alert\""))),
        cancelledPage.substring(cancelledPage.indexOf("role=\"alert\""), cancelledPage.indexOf("</p>", cancelledPage.indexOf("role=\"alert\""))));
      }

  private MockHttpSession loginAs(String username) throws Exception {
    MvcResult loginResult = mockMvc.perform(formLogin("/login")
        .user(username)
        .password("password"))
        .andReturn();
    return (MockHttpSession) loginResult.getRequest().getSession(false);
  }

  private org.hamcrest.Matcher<String> notContains(String value) {
    return org.hamcrest.Matchers.not(containsString(value));
  }
}
