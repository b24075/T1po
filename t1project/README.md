# t1project（Hit & Blow 対戦アプリ）

重複しない3桁の数字を当て合う Hit & Blow を、ブラウザで人対人または人対CPUで対戦できる Spring Boot アプリケーションです。
このファイルでは、GitHubリポジトリを取得してからアプリを起動し、Web画面を開くまでの手順を説明します。
起動後の操作方法は、ユーザーマニュアル（[`src/main/resources/static/manual.html`](src/main/resources/static/manual.html)）を参照してください。

## 1. 前提

| 必要なもの | 内容 |
| --- | --- |
| Git | リポジトリの取得に使います。授業環境では PortableGit Bash を使います。 |
| JDK 25 | `build.gradle` の Java toolchain で 25 を指定しています。 |
| Webブラウザ | Chrome、Edge、Firefox など。人対人を1台で試す場合は、通常ウィンドウとプライベートウィンドウの2つを使います。 |

- Gradle を別途インストールする必要はありません。リポジトリに含まれる Gradle Wrapper（`gradlew` / `gradlew.bat`）が自動で取得します。初回はインターネット接続が必要です。
- 授業環境では、PortableGit Bash を起動すると JDK・Gradle・GitHub CLI の PATH が自動で設定されます。
- JDK のバージョンは次のコマンドで確認できます。`25` と表示されれば準備完了です。

```bash
java -version
```

## 2. リポジトリを取得する

```bash
git clone git@github.com:b24075/T1po.git
cd T1po/t1project
```

以降のコマンドは、すべて `t1project` フォルダで実行します。

## 3. アプリを起動する

```bash
./gradlew bootRun
```

Windows のコマンドプロンプトや PowerShell では `.\gradlew.bat bootRun` を使います。

ログに `Started T1projectApplication` と表示されたら起動完了です。
アプリを停止するときは、このターミナルで `Ctrl + C` を押します。

## 4. Web画面を開く

ブラウザで次のURLを開くと、ログイン画面が表示されます。

- http://localhost:8080/login

演習用に、次の2つのアカウントを用意しています。

| ユーザー名 | パスワード | ロール |
| --- | --- | --- |
| `player1` | `password` | プレイヤー |
| `player2` | `password` | プレイヤー |

これらは演習用アカウントです。認証情報が公開されているため、実運用では使わないでください。

ログインすると「モード選択」画面が表示されます。
ユーザーマニュアルは、ログイン後に次のURLで開けます。

- http://localhost:8080/manual.html

## 5. テストを実行する

```bash
./gradlew test
```

テストは H2 のインメモリDBを使うため、下記のローカルDBファイルには影響しません。

## 6. データの保存先とリセット

- 試合の状態と結果は、H2 のファイルDB `t1project/data/t1project.mv.db` に保存されます。アプリを再起動しても過去の試合結果は残ります。
- `data/` フォルダは Git の管理対象外です。
- データを初期状態に戻したい場合は、アプリを停止してから `data/` フォルダを削除し、再度起動します。テーブルは起動時に `src/main/resources/schema.sql` から自動で作成されます。

## 7. よくあるトラブル

| 症状 | 対処 |
| --- | --- |
| `Cannot find a Java installation ... matching: {languageVersion=25 ...}` | JDK 25 がインストールされていないか、PATH / `JAVA_HOME` が JDK 25 を指していません。`java -version` で確認してください。 |
| `Port 8080 was already in use` | 別のアプリ（以前起動したままの `bootRun` など）が 8080 番ポートを使っています。そのアプリを停止してから起動し直してください。 |
| ログイン後に別のプレイヤーで操作したい | 一度「ログアウト」するか、別のブラウザ／プライベートウィンドウで開いてください。同じブラウザのタブは同じログイン状態を共有します。 |
