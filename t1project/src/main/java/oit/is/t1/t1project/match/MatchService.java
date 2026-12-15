package oit.is.t1.t1project.match;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import oit.is.t1.t1project.game.MatchInterruptionService;
import oit.is.t1.t1project.game.MatchState;

@Service
public class MatchService {

  private final Map<String, MatchState> matches = new ConcurrentHashMap<>();
  private final MatchMapper matchMapper;
  private final MatchInterruptionService matchInterruptionService = new MatchInterruptionService();

  public MatchService(MatchMapper matchMapper) {
    this.matchMapper = matchMapper;
  }

  public MatchInterruptionService interruptionService() {
    return matchInterruptionService;
  }

  public synchronized MatchState findOrCreateHumanMatch(String playerName) {
    MatchState waitingForPlayer = null;
    for (MatchRecord record : matchMapper.findWaitingHumanMatches()) {
      MatchState match = findOrRestore(record);
      if (match.isWaitingForOpponent()) {
        if (!match.getFirstPlayer().equals(playerName)) {
          match.join(playerName);
          if (matchInterruptionService != null) {
            matchInterruptionService.initialize(match);
          }
          saveState(match);
          return match;
        }
        waitingForPlayer = match;
      }
    }
    if (waitingForPlayer != null) {
      return waitingForPlayer;
    }

    MatchState match = new MatchState(
        UUID.randomUUID().toString(), MatchState.PLAYER_VS_PLAYER, playerName, null);
    matchMapper.insert(MatchRecord.from(match));
    matches.put(match.getMatchId(), match);
    return match;
  }

  public MatchState createCpuMatch(String playerName) {
    MatchState match = new MatchState(
        UUID.randomUUID().toString(), MatchState.PLAYER_VS_CPU, playerName, MatchState.CPU_PLAYER);
    match.setSecretNumber(MatchState.CPU_PLAYER, createCpuSecretNumber());
    matchMapper.insert(MatchRecord.from(match));
    matches.put(match.getMatchId(), match);
    return match;
  }

  @Transactional
  public synchronized MatchState createPrivateMatch(String playerName) {
    MatchState match = new MatchState(
        UUID.randomUUID().toString(), MatchState.PRIVATE_MATCH, playerName, null);
    String participationCode = nextPrivateMatchCode();
    match.setParticipationCode(participationCode);
    matchMapper.insert(MatchRecord.from(match));
    matchMapper.reserveParticipationCode(participationCode, match.getMatchId());
    matches.put(match.getMatchId(), match);
    return match;
  }

  @Transactional
  public synchronized MatchState reissuePrivateMatchCode(String matchId, String playerName) {
    MatchState match = requirePrivateMatchOwner(matchId, playerName);
    String previousCode = match.getParticipationCode();
    String newCode = nextPrivateMatchCode();
    matchMapper.reserveParticipationCode(newCode, match.getMatchId());
    if (matchMapper.deactivateParticipationCode(previousCode, match.getMatchId()) != 1) {
      throw new IllegalStateException("現在の参加コードを無効にできません。");
    }
    match.setParticipationCode(newCode);
    saveState(match);
    return match;
  }

  @Transactional
  public synchronized void cancelPrivateMatch(String matchId, String playerName) {
    MatchState match = requirePrivateMatchOwner(matchId, playerName);
    if (matchMapper.deactivateParticipationCode(
        match.getParticipationCode(), match.getMatchId()) != 1) {
      throw new IllegalStateException("現在の参加コードを無効にできません。");
    }
    match.cancel();
    saveState(match);
  }

  public MatchRecord findPrivateMatchByCode(String participationCode) {
    return matchMapper.findByParticipationCode(participationCode);
  }

  @Transactional
  public synchronized MatchState joinPrivateMatch(String participationCode, String playerName) {
    if (participationCode == null || !participationCode.matches("\\d{6}")) {
      return null;
    }
    MatchRecord record = matchMapper.findByParticipationCode(participationCode);
    if (record == null) {
      return null;
    }
    MatchState match = findOrRestore(record);
    if (!MatchState.PRIVATE_MATCH.equals(match.getMode())
        || !match.isWaitingForOpponent()
        || match.getFirstPlayer().equals(playerName)) {
      return null;
    }
    if (matchMapper.deactivateParticipationCode(participationCode, match.getMatchId()) != 1) {
      return null;
    }
    match.join(playerName);
    if (matchInterruptionService != null) {
      matchInterruptionService.initialize(match);
    }
    saveState(match);
    return match;
  }

  public MatchState findById(String matchId) {
    MatchState cached = matches.get(matchId);
    if (cached != null) {
      return cached;
    }
    MatchRecord record = matchMapper.findById(matchId);
    return record == null ? null : findOrRestore(record);
  }

  public void saveState(MatchState match) {
    if (matchMapper.update(MatchRecord.from(match)) == 0) {
      throw new IllegalStateException("保存対象の試合が見つかりません。");
    }
    matches.put(match.getMatchId(), match);
  }

  private MatchState findOrRestore(MatchRecord record) {
    return matches.computeIfAbsent(record.getMatchId(), ignored -> record.toMatchState());
  }

  private MatchState requirePrivateMatchOwner(String matchId, String playerName) {
    MatchState match = findById(matchId);
    if (match == null || !MatchState.PRIVATE_MATCH.equals(match.getMode())) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "プライベートマッチが見つかりません。");
    }
    if (!match.getFirstPlayer().equals(playerName)) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "この試合を操作する権限がありません。");
    }
    if (!match.isWaitingForOpponent()) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "この試合は待機中ではありません。");
    }
    return match;
  }

  private String nextPrivateMatchCode() {
    long sequence = matchMapper.nextPrivateMatchCode();
    if (sequence > 999_999) {
      throw new IllegalStateException("発行できる参加コードの上限に達しました。");
    }
    return String.format(Locale.ROOT, "%06d", sequence);
  }

  private String createCpuSecretNumber() {
    String value;
    do {
      value = String.format(Locale.ROOT, "%03d", ThreadLocalRandom.current().nextInt(1000));
    } while (value.chars().distinct().count() != 3);
    return value;
  }
}
