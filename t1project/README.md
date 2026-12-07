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

- http://localhost/login

演習用に、次の2つのアカウントを用意しています。

| ユーザー名 | パスワード | ロール |
| --- | --- | --- |
| `player1` | `password` | プレイヤー |
| `player2` | `password` | プレイヤー |

これらは演習用アカウントです。認証情報が公開されているため、実運用では使わないでください。

ログインすると「モード選択」画面が表示されます。
ユーザーマニュアルは、ログイン後に次のURLで開けます。

- http://localhost/manual.html

## 5. テストを実行する

```bash
./gradlew test
```

テストは H2 のインメモリDBを使うため、アプリケーションのローカルDBには影響しません。

## 6. データの保存先とリセット

- 試合の状態と結果は、H2 のインメモリDB `t1project` に保存されます。アプリケーションを停止して再起動すると、過去の試合結果は消えます。
- ローカル実行中のデータを初期状態に戻す場合は、アプリケーションを停止して再起動します。テーブルは起動時に `src/main/resources/schema.sql` から自動で作成されます。

## 7. H2 Console でDBを確認・操作する（ローカル開発用）

H2 Console は、ブラウザからアプリが使用中のDBを確認・変更できる開発用の画面です。
ローカル用プロファイル `local` で起動したときだけ有効になり、アプリを起動している端末（`localhost`）からだけ開けます。

### 起動する

```bash
./gradlew bootRun --args='--spring.profiles.active=local'
```

Windows の PowerShell では `.\gradlew.bat bootRun --args="--spring.profiles.active=local"` を使います。

### 開く

アプリにログインする必要はありません。起動した端末のブラウザで次のURLを開きます。

- http://localhost/h2-console

H2 Console のログイン画面で次の値を入力し、**Connect** を押します。

| 項目 | 値 |
| --- | --- |
| JDBC URL | `jdbc:h2:mem:t1project` |
| User Name | `sa` |
| Password | （空欄） |

JDBC URL は既定値（`jdbc:h2:~/test` など）のままにせず、必ず上の値に書き換えてください。違う値のままだと、アプリとは別の空のDBに接続されます。

### SQL を実行する

接続後、画面中央の入力欄にSQLを入力し、**Run** を押します。試合の状態と結果は `matches` テーブルに保存されています。

```sql
-- 参照: 試合の一覧を表示する
SELECT * FROM matches;

-- 更新: 指定した試合の勝者を書き換える
UPDATE matches SET winner = 'player1', status = 'FINISHED' WHERE match_id = '<試合ID>';

-- 削除: 指定した試合を削除する
DELETE FROM matches WHERE match_id = '<試合ID>';
```

UPDATE と DELETE は、実行中のアプリのデータを直接変更します。取り消しはできないため、接続先と `WHERE` 句を確認してから実行してください。

### 注意

- `local` プロファイルはローカル開発専用です。**サーバー環境では `--spring.profiles.active=local` を指定しないでください。** H2 Console からはDBのデータを参照・変更・削除できます。
- 通常の起動（プロファイル指定なし）では H2 Console は無効です。`/h2-console` を開いても、アプリのログイン画面へ転送されます。
- `local` プロファイルでも、ほかの端末から `/h2-console` を開くとアクセスが拒否（403）されます。

## 8. よくあるトラブル

| 症状 | 対処 |
| --- | --- |
| `Cannot find a Java installation ... matching: {languageVersion=25 ...}` | JDK 25 がインストールされていないか、PATH / `JAVA_HOME` が JDK 25 を指していません。`java -version` で確認してください。 |
| `Port 80 was already in use` | 別のアプリ（以前起動したままの `bootRun` など）が 80 番ポートを使っています。そのアプリを停止してから起動し直してください。 |
| ログイン後に別のプレイヤーで操作したい | 一度「ログアウト」するか、別のブラウザ／プライベートウィンドウで開いてください。同じブラウザのタブは同じログイン状態を共有します。 |
