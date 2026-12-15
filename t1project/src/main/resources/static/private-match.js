(() => {
  const page = document.getElementById("private-match");
  const status = document.getElementById("private-match-status");
  if (!page || !status) {
    return;
  }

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
      const result = await response.json();
      if (result.joined) {
        status.textContent = "相手が参加しました。対戦画面へ移動します。";
        window.location.assign(result.gameUrl);
      }
    } catch (error) {
      // 一時的な通信エラーでは待機画面を維持し、次回の確認を続ける。
    }
  };

  checkStatus();
  window.setInterval(checkStatus, 2000);
})();