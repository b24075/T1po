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

## 7. H2 Console でDBを確認・操作する

H2 Console は、ブラウザからアプリが使用中のDBを確認・変更できる管理画面です。
起動時に指定するプロファイルによって、使えるかどうかと操作できる範囲が変わります。

| プロファイル | 用途 | Console を開ける端末 | DBで許可される操作 |
| --- | --- | --- | --- |
| 指定なし | 通常の起動 | なし（Console は無効） | - |
| `local` | 自分のPCでの開発 | アプリを起動した端末（`localhost`）だけ | 参照・更新・削除 |
| `test` | インターネットから到達できるテストサーバー | 管理者アカウントを持つ全端末 | 参照・更新・削除 |
| `prod` | 本番サーバー | 管理者アカウントを持つ全端末 | 参照のみ（UPDATE・DELETE はDBが拒否） |

どのプロファイルでも、Console を開くときとDBに接続するときの両方で、チーム共通の **Console 管理者アカウント** が必要です。
プレイヤー用のアカウント（`player1` など）では開けません。

### 管理者アカウントを設定する

管理者アカウントは環境変数で与えます。**ユーザー名とパスワードは、リポジトリのファイル（README・properties・Issue・PRなど）に書かないでください。** 値はチーム内で別の手段で共有します。

| 環境変数 | 内容 |
| --- | --- |
| `T1_H2_CONSOLE_USERNAME` | 管理者のユーザー名。英字で始まる英数字と `_` だけを使い、`sa` 以外にする |
| `T1_H2_CONSOLE_PASSWORD` | 管理者のパスワード |
| `T1_DB_ADMIN_PASSWORD`（任意） | アプリ用DB管理者 `sa` のパスワード。通常は設定しない（未設定なら起動ごとにランダムに生成され、Console から `sa` では接続できない） |

`local`・`test`・`prod` で起動するときに `T1_H2_CONSOLE_USERNAME` と `T1_H2_CONSOLE_PASSWORD` が未設定だと、アプリは起動に失敗します。

### 起動する

PortableGit Bash では、環境変数を設定してから起動します（`<...>` はチームで共有した値に置き換えます）。

```bash
export T1_H2_CONSOLE_USERNAME='<ユーザー名>'
export T1_H2_CONSOLE_PASSWORD='<パスワード>'
./gradlew bootRun --args='--spring.profiles.active=local'
```

PowerShell の場合は次のとおりです。

```powershell
$env:T1_H2_CONSOLE_USERNAME = '<ユーザー名>'
$env:T1_H2_CONSOLE_PASSWORD = '<パスワード>'
.\gradlew.bat bootRun --args="--spring.profiles.active=local"
```

テストサーバーでは `local` を `test`、本番サーバーでは `prod` に置き換えます。
**テストサーバーと本番サーバーでプロファイルを取り違えないでください。** 本番で `test` を指定すると、Console から本番データを更新・削除できてしまいます。サーバーでは `local` も使わないでください。

### 開く

ブラウザで次のURLを開きます。サーバーの場合は `localhost` をサーバーのアドレスに置き換えます。

- http://localhost/h2-console

ブラウザのユーザー名・パスワード入力画面が表示されたら、管理者アカウントを入力します。
続いて H2 Console のログイン画面で次の値を入力し、**Connect** を押します。

| 項目 | 値 |
| --- | --- |
| JDBC URL | `jdbc:h2:mem:t1project` |
| User Name | 管理者のユーザー名（`T1_H2_CONSOLE_USERNAME` の値） |
| Password | 管理者のパスワード（`T1_H2_CONSOLE_PASSWORD` の値） |

JDBC URL は既定値（`jdbc:h2:~/test` など）のままにせず、必ず上の値に書き換えてください。違う値のままだと、アプリとは別の空のDBに接続されます。

### SQL を実行する

接続後、画面中央の入力欄にSQLを入力し、**Run** を押します。試合の状態と結果は `matches` テーブルに保存されています。

```sql
-- 参照: 試合の一覧を表示する
SELECT * FROM matches;

-- 更新: 指定した試合の勝者を書き換える（local・test のみ）
UPDATE matches SET winner = 'player1', status = 'FINISHED' WHERE match_id = '<試合ID>';

-- 削除: 指定した試合を削除する（local・test のみ）
DELETE FROM matches WHERE match_id = '<試合ID>';
```

UPDATE と DELETE は、実行中のアプリのデータを直接変更します。取り消しはできないため、接続先と `WHERE` 句を確認してから実行してください。
`prod` では UPDATE・DELETE を実行すると権限エラー（`Not enough rights`）になり、データは変更されません。
行の追加（INSERT）とテーブルの作成・変更・削除は、どのプロファイルでも許可していません。

### 注意

- 通常の起動（プロファイル指定なし）では H2 Console は無効です。`/h2-console` を開いても、アプリのログイン画面へ転送されます。
- `local` では、ほかの端末から `/h2-console` を開くと、管理者アカウントを入力してもアクセスが拒否（403）されます。
- `test`・`prod` で Console をインターネットから利用できるかは、アプリの設定だけでは決まりません。サーバーのファイアウォールやネットワークで 80 番ポートへの接続を許可する設定が別途必要です。実環境での公開確認はサーバー管理者が行います。
- 管理者アカウントはチーム共通のため、誰が操作したかは記録されません。漏えいした場合は、サーバーの環境変数を新しい値に変更してアプリを再起動してください。

## 8. よくあるトラブル

| 症状 | 対処 |
| --- | --- |
| `Cannot find a Java installation ... matching: {languageVersion=25 ...}` | JDK 25 がインストールされていないか、PATH / `JAVA_HOME` が JDK 25 を指していません。`java -version` で確認してください。 |
| `Port 80 was already in use` | 別のアプリ（以前起動したままの `bootRun` など）が 80 番ポートを使っています。そのアプリを停止してから起動し直してください。 |
| ログイン後に別のプレイヤーで操作したい | 一度「ログアウト」するか、別のブラウザ／プライベートウィンドウで開いてください。同じブラウザのタブは同じログイン状態を共有します。 |
