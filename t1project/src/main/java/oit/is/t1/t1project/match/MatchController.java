package oit.is.t1.t1project.match;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;

import oit.is.t1.t1project.game.MatchState;

@Controller
public class MatchController {

  private final MatchService matchService;

  public MatchController(MatchService matchService) {
    this.matchService = matchService;
  }

  @PostMapping("/matches/human")
  public String startHumanMatch(Authentication authentication) {
    MatchState match = matchService.findOrCreateHumanMatch(authentication.getName());
    return redirectToGame(match);
  }

  @PostMapping("/matches/cpu")
  public String startCpuMatch(Authentication authentication) {
    MatchState match = matchService.createCpuMatch(authentication.getName());
    return redirectToGame(match);
  }

  @PostMapping("/matches/private")
  public String createPrivateMatch(Authentication authentication) {
    MatchState match = matchService.createPrivateMatch(authentication.getName());
    return redirectToPrivateMatch(match);
  }

  @GetMapping("/matches/private")
  public String privateMatch(
      @RequestParam("matchId") String matchId,
      Authentication authentication,
      Model model) {
    MatchState match = matchService.findById(matchId);
    if (match == null || !MatchState.PRIVATE_MATCH.equals(match.getMode())) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "プライベートマッチが見つかりません。");
    }
    if (!match.getFirstPlayer().equals(authentication.getName())) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "この試合を表示する権限がありません。");
    }
    if (!match.isWaitingForOpponent()) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "この試合は待機中ではありません。");
    }
    model.addAttribute("matchId", match.getMatchId());
    model.addAttribute("participationCode", match.getParticipationCode());
    return "private-match";
  }

  @GetMapping("/matches/private/join")
  public String privateJoin(
      @RequestParam(name = "error", defaultValue = "false") boolean error,
      Model model) {
    model.addAttribute("joinError", error);
    return "private-join";
  }

  @PostMapping("/matches/private/join")
  public String joinPrivateMatch(
      @RequestParam("participationCode") String participationCode,
      Authentication authentication) {
    MatchState match = matchService.joinPrivateMatch(participationCode, authentication.getName());
    if (match == null) {
      return "redirect:/matches/private/join?error=true";
    }
    return redirectToGame(match);
  }

  @GetMapping("/matches/private/status")
  @ResponseBody
  public Map<String, Object> privateMatchStatus(
      @RequestParam("matchId") String matchId,
      Authentication authentication) {
    MatchState match = matchService.findById(matchId);
    if (match == null || !MatchState.PRIVATE_MATCH.equals(match.getMode())) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "プライベートマッチが見つかりません。");
    }
    if (!match.getFirstPlayer().equals(authentication.getName())) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "この試合を表示する権限がありません。");
    }
    boolean joined = match.getSecondPlayer() != null;
    return Map.of(
        "joined", joined,
        "gameUrl", joined ? "/game?matchId=" + match.getMatchId() : "");
  }

  @PostMapping("/matches/private/reissue")
  public String reissuePrivateMatchCode(
      @RequestParam("matchId") String matchId,
      Authentication authentication) {
    MatchState match = matchService.reissuePrivateMatchCode(matchId, authentication.getName());
    return redirectToPrivateMatch(match);
  }

  @PostMapping("/matches/private/cancel")
  public String cancelPrivateMatch(
      @RequestParam("matchId") String matchId,
      Authentication authentication) {
    matchService.cancelPrivateMatch(matchId, authentication.getName());
    return "redirect:/mode";
  }

  private String redirectToGame(MatchState match) {
    return "redirect:/game?matchId=" + match.getMatchId();
  }

  private String redirectToPrivateMatch(MatchState match) {
    return "redirect:/matches/private?matchId=" + match.getMatchId();
  }
}
