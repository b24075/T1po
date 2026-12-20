package oit.is.t1.t1project.game;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

class MatchInterruptionServiceTest {

  private static final Instant START = Instant.parse("2026-12-15T00:00:00Z");

  @Test
  void 二人目参加から3分未満は中断しない() {
    MutableClock clock = new MutableClock();
    MatchInterruptionService service = new MatchInterruptionService(clock);
    MatchState match = humanMatch();

    service.initialize(match);
    clock.set(START.plusSeconds(179));

    assertFalse(service.checkAccess(match, "player1"));
    assertFalse(match.isInterrupted());
  }

  @Test
  void 二人目参加からちょうど3分経過すると中断する() {
    MutableClock clock = new MutableClock();
    MatchInterruptionService service = new MatchInterruptionService(clock);
    MatchState match = humanMatch();

    service.initialize(match);
    clock.set(START.plusSeconds(180));

    assertTrue(service.checkAccess(match, "player1"));
    assertTrue(match.isInterrupted());
  }

  @Test
  void 人対CPU戦は中断しない() {
    MutableClock clock = new MutableClock();
    MatchInterruptionService service = new MatchInterruptionService(clock);
    MatchState match = new MatchState("cpu", MatchState.PLAYER_VS_CPU, "player1", MatchState.CPU_PLAYER);

    service.initialize(match);
    clock.set(START.plusSeconds(180));

    assertFalse(service.checkAccess(match, "player1"));
  }

  private MatchState humanMatch() {
    return new MatchState("human", MatchState.PLAYER_VS_PLAYER, "player1", "player2");
  }

  private static class MutableClock extends Clock {
    private Instant instant = START;

    void set(Instant instant) {
      this.instant = instant;
    }

    @Override
    public ZoneOffset getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(java.time.ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return instant;
    }
  }
}
