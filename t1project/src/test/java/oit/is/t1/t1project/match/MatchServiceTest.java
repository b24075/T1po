package oit.is.t1.t1project.match;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

import oit.is.t1.t1project.game.GameSetupService;
import oit.is.t1.t1project.game.HitBlowService;
import oit.is.t1.t1project.game.MatchState;
import oit.is.t1.t1project.result.MatchResult;
import oit.is.t1.t1project.result.ResultService;

@MybatisTest
@Import(MatchService.class)
class MatchServiceTest {

  @Autowired
  private MatchService service;

  @Autowired
  private MatchMapper matchMapper;

  @Test
  void 人対人の二人目は同じ待機試合へ参加する() {
    MatchState first = service.findOrCreateHumanMatch("player-a");
    MatchState second = service.findOrCreateHumanMatch("player-b");

    assertEquals(first.getMatchId(), second.getMatchId());
    assertEquals("player-b", first.getSecondPlayer());
    assertFalse(first.isWaitingForOpponent());
  }

  @Test
  void 人対CPUではCPU参加者を持つ別個の試合を作成する() {
    MatchState first = service.createCpuMatch("player-a");
    MatchState second = service.createCpuMatch("player-a");

    assertNotEquals(first.getMatchId(), second.getMatchId());
    assertEquals(MatchState.PLAYER_VS_CPU, first.getMode());
    assertEquals(MatchState.CPU_PLAYER, first.getSecondPlayer());
    assertTrue(first.hasSecretNumber(MatchState.CPU_PLAYER));
    assertFalse(first.isWaitingForOpponent());
  }

  @Test
  void プライベートマッチはUUIDと異なる6桁コードを発行してMapperから検索できる() {
    MatchState match = service.createPrivateMatch("private-owner");

    assertTrue(match.getParticipationCode().matches("\\d{6}"));
    assertNotEquals(match.getMatchId(), match.getParticipationCode());
    assertEquals(match.getMatchId(),
        service.findPrivateMatchByCode(match.getParticipationCode()).getMatchId());
    assertEquals(MatchState.PRIVATE_MATCH, matchMapper.findById(match.getMatchId()).getMode());
  }

  @Test
  void コード再発行はUUIDを保ち旧コードを無効にする() {
    MatchState created = service.createPrivateMatch("reissue-owner");
    String oldCode = created.getParticipationCode();

    MatchState reissued = service.reissuePrivateMatchCode(created.getMatchId(), "reissue-owner");

    assertEquals(created.getMatchId(), reissued.getMatchId());
    assertNotEquals(oldCode, reissued.getParticipationCode());
    assertNull(service.findPrivateMatchByCode(oldCode));
    assertEquals(created.getMatchId(),
        service.findPrivateMatchByCode(reissued.getParticipationCode()).getMatchId());
  }

  @Test
  void キャンセルするとコードは無効になり再利用されない() {
    MatchState match = service.createPrivateMatch("cancel-owner");
    String code = match.getParticipationCode();

    service.cancelPrivateMatch(match.getMatchId(), "cancel-owner");
    MatchState cancelled = service.findById(match.getMatchId());
    MatchState anotherMatch = service.createPrivateMatch("another-owner");

    assertTrue(cancelled.isCancelled());
    assertEquals("CANCELLED", cancelled.getStatus());
    assertNull(cancelled.getParticipationCode());
    assertNull(service.findPrivateMatchByCode(code));
    assertNotEquals(code, anotherMatch.getParticipationCode());
  }

  @Test
  void 同時作成でも参加コードが重複しない() throws Exception {
    try (var executor = Executors.newFixedThreadPool(6)) {
      List<Callable<String>> tasks = java.util.stream.IntStream.range(0, 12)
          .<Callable<String>>mapToObj(
              index -> () -> service.createPrivateMatch("parallel-owner-" + index).getParticipationCode())
          .toList();

      Set<String> codes = new HashSet<>();
      for (var result : executor.invokeAll(tasks)) {
        codes.add(result.get());
      }

      assertEquals(12, codes.size());
      assertTrue(codes.stream().allMatch(code -> code.matches("\\d{6}")));
    }
  }

  @Test
  void 参加者ターンと予想履歴は試合IDごとに分離される() {
    GameSetupService setupService = new GameSetupService();
    HitBlowService hitBlowService = new HitBlowService();

    MatchState first = service.findOrCreateHumanMatch("first-a");
    service.findOrCreateHumanMatch("first-b");
    MatchState second = service.findOrCreateHumanMatch("second-a");
    service.findOrCreateHumanMatch("second-b");
    setupService.setSecretNumber(first, "first-a", "123");
    setupService.setSecretNumber(first, "first-b", "456");
    setupService.setSecretNumber(second, "second-a", "789");
    setupService.setSecretNumber(second, "second-b", "012");

    hitBlowService.submitGuess(first, "first-a", "465");

    assertEquals(1, first.getGuessHistory().size());
    assertTrue(first.isCurrentTurn("first-b"));
    assertTrue(second.getGuessHistory().isEmpty());
    assertTrue(second.isCurrentTurn("second-a"));
    assertFalse(second.isFinished());
  }

  @Test
  void 試合状態と終了結果をDBから復元する() {
    GameSetupService setupService = new GameSetupService();
    HitBlowService hitBlowService = new HitBlowService();
    MatchState match = service.findOrCreateHumanMatch("restore-a");
    service.findOrCreateHumanMatch("restore-b");
    setupService.setSecretNumber(match, "restore-a", "123");
    setupService.setSecretNumber(match, "restore-b", "456");
    hitBlowService.submitGuess(match, "restore-a", "465");
    service.saveState(match);

    MatchState restored = new MatchService(matchMapper).findById(match.getMatchId());
    assertEquals("restore-b", restored.getSecondPlayer());
    assertEquals("restore-b", restored.getCurrentTurn());
    assertEquals("IN_PROGRESS", restored.getStatus());
    assertTrue(restored.hasSecretNumber("restore-a"));
    assertTrue(restored.hasSecretNumber("restore-b"));

    hitBlowService.submitGuess(restored, "restore-b", "123");
    new MatchService(matchMapper).saveState(restored);
    MatchResult result = new ResultService(matchMapper).findByMatchId(match.getMatchId());

    assertEquals("restore-b", result.winner());
    assertEquals("restore-a", result.firstPlayer());
    assertEquals("restore-b", result.secondPlayer());
  }
}
