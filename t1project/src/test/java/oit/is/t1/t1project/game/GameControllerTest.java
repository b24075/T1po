package oit.is.t1.t1project.game;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import oit.is.t1.t1project.match.MatchMapper;
import oit.is.t1.t1project.match.MatchRecord;
import oit.is.t1.t1project.match.MatchService;

@SpringBootTest
@AutoConfigureMockMvc
class GameControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private MatchService matchService;

  @Autowired
  private MatchMapper matchMapper;

  @Autowired
  private GameSetupService gameSetupService;

  @Test
  void 決定済みの秘密の数字は対戦画面に表示されない() throws Exception {
    MatchState match = matchService.createCpuMatch("player2");
    gameSetupService.setSecretNumber(match, "player2", "123");
    MockHttpSession session = loginAs("player2");

    mockMvc.perform(get("/game").param("matchId", match.getMatchId()).session(session))
        .andExpect(status().isOk())
        .andExpect(content().string(not(containsString("123"))));
  }

  @Test
  void 対戦画面にログイン中のプレイヤー名が表示される() throws Exception {
    MatchState match = matchService.createCpuMatch("player2");
    MockHttpSession session = loginAs("player2");

    mockMvc.perform(get("/game").param("matchId", match.getMatchId()).session(session))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("プレイヤー:")))
        .andExpect(content().string(containsString("player2")));
  }

  @Test
  void 参加していない試合の対戦画面は表示できない() throws Exception {
    MatchState match = matchService.createCpuMatch("player1");
    MockHttpSession session = loginAs("player2");

    mockMvc.perform(get("/game").param("matchId", match.getMatchId()).session(session))
        .andExpect(status().isForbidden());
  }

  @Test
  void プライベートマッチの両参加者は秘密の数字を設定して対戦画面を利用できる() throws Exception {
    MatchState created = matchService.createPrivateMatch("player1");
    MatchState match = matchService.joinPrivateMatch(created.getParticipationCode(), "player2");
    MockHttpSession firstSession = loginAs("player1");
    MockHttpSession secondSession = loginAs("player2");

    mockMvc.perform(post("/game/secret")
        .with(csrf()).session(firstSession)
        .param("matchId", match.getMatchId()).param("secretNumber", "123"))
        .andExpect(status().is3xxRedirection());
    mockMvc.perform(get("/game").session(firstSession).param("matchId", match.getMatchId()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("秘密の数字を決定済みです。")));
    mockMvc.perform(get("/game").session(secondSession).param("matchId", match.getMatchId()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("秘密の数字を決定")));

    mockMvc.perform(post("/game/secret")
        .with(csrf()).session(secondSession)
        .param("matchId", match.getMatchId()).param("secretNumber", "456"))
        .andExpect(status().is3xxRedirection());
    mockMvc.perform(get("/game").session(firstSession).param("matchId", match.getMatchId()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("予想入力")));
    mockMvc.perform(get("/game").session(secondSession).param("matchId", match.getMatchId()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("相手のターンです。")));
  }

  @Test
  void Cpu戦終了後は結果画面からモード選択へ戻れる() throws Exception {
    MatchState match = matchService.createCpuMatch("player2");
    gameSetupService.setSecretNumber(match, "player2", "123");
    String cpuSecretNumber = match.secretNumberOf(MatchState.CPU_PLAYER);
    MockHttpSession session = loginAs("player2");

    mockMvc.perform(post("/game/guess")
        .with(csrf())
        .session(session)
        .param("matchId", match.getMatchId())
        .param("guess", cpuSecretNumber))
        .andExpect(status().is3xxRedirection());

    mockMvc.perform(get("/result")
        .session(session)
        .param("matchId", match.getMatchId()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("player2")))
        .andExpect(content().string(containsString("CPU")))
        .andExpect(content().string(containsString("/mode")));
  }

  @Test
  void 通常人対人では相手の数字決定と予想が状態取得に反映される() throws Exception {
    MatchState match = createHumanMatch("player1", "player2");
    MockHttpSession firstSession = loginAs("player1");
    MockHttpSession secondSession = loginAs("player2");

    mockMvc.perform(get("/game/status").session(secondSession).param("matchId", match.getMatchId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.waitingForOpponent").value(false))
        .andExpect(jsonPath("$.secretNumberSet").value(false))
        .andExpect(jsonPath("$.bothPlayersReady").value(false))
        .andExpect(jsonPath("$.guessHistory.length()").value(0));

    setSecretNumber(firstSession, match, "123");
    setSecretNumber(secondSession, match, "456");
    mockMvc.perform(get("/game/status").session(secondSession).param("matchId", match.getMatchId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.secretNumberSet").value(true))
        .andExpect(jsonPath("$.bothPlayersReady").value(true))
        .andExpect(jsonPath("$.myTurn").value(false));

    submitGuess(firstSession, match, "465");
    mockMvc.perform(get("/game/status").session(secondSession).param("matchId", match.getMatchId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.myTurn").value(true))
        .andExpect(jsonPath("$.finished").value(false))
        .andExpect(jsonPath("$.lastResult.hits").value(1))
        .andExpect(jsonPath("$.lastResult.blows").value(2))
        .andExpect(jsonPath("$.guessHistory.length()").value(1))
        .andExpect(jsonPath("$.guessHistory[0].playerName").value("player1"))
        .andExpect(jsonPath("$.guessHistory[0].guess").value("465"))
        .andExpect(jsonPath("$.guessHistory[0].hits").value(1))
        .andExpect(jsonPath("$.guessHistory[0].blows").value(2));
  }

  @Test
  void プライベートマッチでは相手の予想と試合終了が状態取得に反映される() throws Exception {
    MatchState created = matchService.createPrivateMatch("player1");
    MatchState match = matchService.joinPrivateMatch(created.getParticipationCode(), "player2");
    MockHttpSession firstSession = loginAs("player1");
    MockHttpSession secondSession = loginAs("player2");
    setSecretNumber(firstSession, match, "123");
    setSecretNumber(secondSession, match, "456");

    submitGuess(firstSession, match, "789");
    mockMvc.perform(get("/game/status").session(secondSession).param("matchId", match.getMatchId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.myTurn").value(true))
        .andExpect(jsonPath("$.guessHistory.length()").value(1))
        .andExpect(jsonPath("$.guessHistory[0].guess").value("789"))
        .andExpect(jsonPath("$.lastResult.hits").value(0))
        .andExpect(jsonPath("$.lastResult.blows").value(0));

    submitGuess(secondSession, match, "123");
    mockMvc.perform(get("/game/status").session(firstSession).param("matchId", match.getMatchId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.finished").value(true))
        .andExpect(jsonPath("$.winner").value("player2"))
        .andExpect(jsonPath("$.guessHistory.length()").value(2))
        .andExpect(jsonPath("$.guessHistory[1].playerName").value("player2"))
        .andExpect(jsonPath("$.lastResult.hits").value(3));
  }

  @Test
  void 状態取得のレスポンスに秘密の数字は含まれない() throws Exception {
    MatchState match = createHumanMatch("player1", "player2");
    MockHttpSession firstSession = loginAs("player1");
    MockHttpSession secondSession = loginAs("player2");
    setSecretNumber(firstSession, match, "907");
    setSecretNumber(secondSession, match, "815");

    for (MockHttpSession session : new MockHttpSession[] { firstSession, secondSession }) {
      mockMvc.perform(get("/game/status").session(session).param("matchId", match.getMatchId()))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.bothPlayersReady").value(true))
          .andExpect(jsonPath("$.secretNumber").doesNotExist())
          .andExpect(jsonPath("$.opponentSecretNumber").doesNotExist())
          .andExpect(content().string(not(containsString("907"))))
          .andExpect(content().string(not(containsString("815"))));
    }
  }

  @Test
  void 参加していない試合の状態は取得できない() throws Exception {
    MatchState match = matchService.createCpuMatch("player1");
    MockHttpSession session = loginAs("player2");

    mockMvc.perform(get("/game/status").session(session).param("matchId", match.getMatchId()))
        .andExpect(status().isForbidden())
        .andExpect(content().string(not(containsString("guessHistory"))));
    mockMvc.perform(get("/game/status").session(session).param("matchId", "missing-match"))
        .andExpect(status().isNotFound());
  }

  @Test
  void 自動更新のスクリプトは人対人の対戦画面だけで読み込まれる() throws Exception {
    MatchState humanMatch = createHumanMatch("player1", "player2");
    MatchState cpuMatch = matchService.createCpuMatch("player1");
    MockHttpSession session = loginAs("player1");

    mockMvc.perform(get("/game").session(session).param("matchId", humanMatch.getMatchId()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("/game.js")))
        .andExpect(content().string(containsString("/game/status?matchId=" + humanMatch.getMatchId())));
    mockMvc.perform(get("/game").session(session).param("matchId", cpuMatch.getMatchId()))
        .andExpect(status().isOk())
        .andExpect(content().string(not(containsString("/game.js"))));
  }

  @Test
  void 中断された試合は再訪時に説明とモード選択操作を表示し秘密と予想を拒否する() throws Exception {
    MatchState match = createHumanMatch("player1", "player2");
    match.interrupt();
    matchService.saveState(match);
    MockHttpSession session = loginAs("player1");

    mockMvc.perform(get("/game/status").session(session).param("matchId", match.getMatchId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.interrupted").value(true));
    mockMvc.perform(get("/game").session(session).param("matchId", match.getMatchId()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("試合が中断されました")))
        .andExpect(content().string(containsString("モード選択へ戻る")))
        .andExpect(content().string(not(containsString("name=\"secretNumber\""))))
        .andExpect(content().string(not(containsString("name=\"guess\""))));

    mockMvc.perform(post("/game/secret").with(csrf()).session(session)
        .param("matchId", match.getMatchId()).param("secretNumber", "123"))
        .andExpect(status().is3xxRedirection());
    mockMvc.perform(post("/game/guess").with(csrf()).session(session)
        .param("matchId", match.getMatchId()).param("guess", "123"))
        .andExpect(status().is3xxRedirection());
  }

  /** 通常人対人の待機列を経由せず、指定した2人の人対人試合を作る（他のテストの待機試合と組まれないようにする）。 */
  private MatchState createHumanMatch(String firstPlayer, String secondPlayer) {
    MatchState waiting = new MatchState(
        UUID.randomUUID().toString(), MatchState.PLAYER_VS_PLAYER, firstPlayer, null);
    matchMapper.insert(MatchRecord.from(waiting));
    MatchState match = matchService.findById(waiting.getMatchId());
    match.join(secondPlayer);
    matchService.saveState(match);
    return match;
  }

  private void setSecretNumber(MockHttpSession session, MatchState match, String secretNumber) throws Exception {
    mockMvc.perform(post("/game/secret")
        .with(csrf()).session(session)
        .param("matchId", match.getMatchId()).param("secretNumber", secretNumber))
        .andExpect(status().is3xxRedirection());
  }

  private void submitGuess(MockHttpSession session, MatchState match, String guess) throws Exception {
    mockMvc.perform(post("/game/guess")
        .with(csrf()).session(session)
        .param("matchId", match.getMatchId()).param("guess", guess))
        .andExpect(status().is3xxRedirection());
  }

  private MockHttpSession loginAs(String username) throws Exception {
    MvcResult loginResult = mockMvc.perform(formLogin("/login")
        .user(username)
        .password("password"))
        .andReturn();
    return (MockHttpSession) loginResult.getRequest().getSession(false);
  }
}
