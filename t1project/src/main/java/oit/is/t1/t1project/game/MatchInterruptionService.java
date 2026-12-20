package oit.is.t1.t1project.game;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class MatchInterruptionService {

  public static final Duration INACTIVITY_LIMIT = Duration.ofMinutes(3);

  private final Clock clock;
  private final Map<String, Map<String, Instant>> lastAccessByMatch = new ConcurrentHashMap<>();

  @Autowired
  public MatchInterruptionService() {
    this(Clock.systemUTC());
  }

  public MatchInterruptionService(Clock clock) {
    this.clock = clock;
  }

  public synchronized void initialize(MatchState match) {
    if (!isHumanMatch(match) || match.isWaitingForOpponent()) {
      return;
    }
    Instant now = clock.instant();
    Map<String, Instant> access = lastAccessByMatch.computeIfAbsent(match.getMatchId(), ignored -> {
      Map<String, Instant> initial = new ConcurrentHashMap<>();
      initial.put(match.getFirstPlayer(), now);
      initial.put(match.getSecondPlayer(), now);
      return initial;
    });
    access.putIfAbsent(match.getFirstPlayer(), now);
    access.putIfAbsent(match.getSecondPlayer(), now);
  }

  public synchronized boolean checkAccess(MatchState match, String playerName) {
    if (!isHumanMatch(match) || match.isWaitingForOpponent()) {
      return false;
    }
    if (!match.isParticipant(playerName)) {
      return false;
    }

    initialize(match);
    Instant now = clock.instant();
    Map<String, Instant> access = lastAccessByMatch.get(match.getMatchId());
    access.put(playerName, now);

    for (String participant : access.keySet()) {
      Instant lastAccess = access.get(participant);
      if (Duration.between(lastAccess, now).compareTo(INACTIVITY_LIMIT) >= 0) {
        match.interrupt();
        lastAccessByMatch.remove(match.getMatchId());
        return true;
      }
    }
    return match.isInterrupted();
  }

  private boolean isHumanMatch(MatchState match) {
    return MatchState.PLAYER_VS_PLAYER.equals(match.getMode())
        || MatchState.PRIVATE_MATCH.equals(match.getMode());
  }
}
