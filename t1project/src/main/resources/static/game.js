// 人対人・プライベートマッチの対戦画面を、再読み込みなしで最新の試合状態に更新する。
// 2秒ごとに /game/status を取得し、状態が変わったときだけ表示を書き換える。
(() => {
  const POLLING_INTERVAL_MS = 2000;

  const page = document.getElementById("game");
  const waitingArea = document.getElementById("game-waiting");
  const board = document.getElementById("game-board");
  const turnArea = document.getElementById("game-turn");
  if (!page || !waitingArea || !board || !turnArea) {
    return;
  }

  const csrfParameter = document.querySelector('meta[name="_csrf_parameter"]')?.content;
  const csrfToken = document.querySelector('meta[name="_csrf"]')?.content;
  let lastStatusJson = null;
  let timerId = null;

  const element = (tag, attributes = {}, children = []) => {
    const node = document.createElement(tag);
    Object.entries(attributes).forEach(([name, value]) => node.setAttribute(name, value));
    children.forEach((child) => node.append(child));
    return node;
  };

  const renderWaiting = (status) => {
    waitingArea.replaceChildren();
    if (status.waitingForOpponent) {
      waitingArea.append(element("p", { role: "status" }, ["対戦相手を待っています。"]));
    }
  };

  const renderBoard = (status) => {
    board.replaceChildren();
    if (status.lastResult) {
      board.append(element("section", { "aria-label": "直前の判定結果" }, [
        element("h2", {}, ["直前の判定結果"]),
        element("p", {}, [`${status.lastResult.hits} Hit / ${status.lastResult.blows} Blow`])
      ]));
    }
    if (status.guessHistory.length > 0) {
      const rows = status.guessHistory.map((record) => element("tr", {}, [
        element("td", {}, [record.playerName]),
        element("td", {}, [record.guess]),
        element("td", {}, [String(record.hits)]),
        element("td", {}, [String(record.blows)])
      ]));
      board.append(element("section", { "aria-label": "予想履歴" }, [
        element("h2", {}, ["予想履歴"]),
        element("table", {}, [
          element("thead", {}, [element("tr", {}, [
            element("th", {}, ["プレイヤー"]),
            element("th", {}, ["予想"]),
            element("th", {}, ["Hit"]),
            element("th", {}, ["Blow"])
          ])]),
          element("tbody", {}, rows)
        ])
      ]));
    }
  };

  const guessForm = () => {
    const form = element("form", { action: page.dataset.guessUrl, method: "post" }, [
      element("input", { type: "hidden", name: "matchId", value: page.dataset.matchId }),
      element("label", { for: "guess" }, ["重複のない3桁の予想"]),
      element("input", {
        id: "guess", name: "guess", type: "text", inputmode: "numeric",
        pattern: "[0-9]{3}", maxlength: "3", required: ""
      }),
      element("button", { type: "submit" }, ["予想する"])
    ]);
    if (csrfParameter && csrfToken) {
      form.append(element("input", { type: "hidden", name: csrfParameter, value: csrfToken }));
    }
    return form;
  };

  const renderTurn = (status) => {
    // 入力途中の予想が消えないよう、書き換え前の値とフォーカスを引き継ぐ。
    const currentInput = document.getElementById("guess");
    const typedGuess = currentInput ? currentInput.value : "";
    const hadFocus = currentInput !== null && document.activeElement === currentInput;

    turnArea.replaceChildren();
    if (status.interrupted) {
      turnArea.append(element("section", { "aria-label": "試合中断" }, [
        element("h2", {}, ["試合が中断されました"]),
        element("p", {}, ["片方のプレイヤーから3分間アクセスがありませんでした。"]),
        element("a", { href: page.dataset.modeUrl }, ["モード選択へ戻る"])
      ]));
    } else if (status.finished) {
      turnArea.append(element("section", {}, [
        element("h2", {}, ["試合終了"]),
        element("p", {}, [`${status.winner} の勝利です。`]),
        element("a", { href: page.dataset.resultUrl }, ["結果を見る"]),
        " ",
        element("a", { href: page.dataset.modeUrl }, ["モード選択に戻る"])
      ]));
    } else if (status.bothPlayersReady && status.myTurn) {
      turnArea.append(element("section", {}, [
        element("h2", {}, ["予想入力"]),
        element("p", {}, ["両者の秘密の数字が決定しました。"]),
        guessForm()
      ]));
      const newInput = document.getElementById("guess");
      newInput.value = typedGuess;
      if (hadFocus) {
        newInput.focus();
      }
    } else if (status.bothPlayersReady) {
      turnArea.append(element("p", {}, ["相手のターンです。"]));
    } else if (!status.waitingForOpponent) {
      turnArea.append(element("p", {}, ["両者が秘密の数字を決定するまで予想入力はできません。"]));
    }
  };

  const checkStatus = async () => {
    try {
      const response = await fetch(page.dataset.statusUrl, {
        credentials: "same-origin",
        headers: { Accept: "application/json" },
        cache: "no-store"
      });
      if (!response.ok) {
        return;
      }
      const statusJson = await response.text();
      if (statusJson === lastStatusJson) {
        return;
      }
      lastStatusJson = statusJson;
      const status = JSON.parse(statusJson);
      renderWaiting(status);
      renderBoard(status);
      renderTurn(status);
      if ((status.finished || status.interrupted) && timerId !== null) {
        window.clearInterval(timerId);
        timerId = null;
      }
    } catch (error) {
      // 一時的な通信エラーでは表示を維持し、次回の取得を続ける。
    }
  };

  checkStatus();
  timerId = window.setInterval(checkStatus, POLLING_INTERVAL_MS);
})();
